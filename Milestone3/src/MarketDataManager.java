import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * Reads the CSV files and organizes stocks.
 *
 * <p>Milestone 3: loading is validated. Every file and row is checked (see {@link CsvRowParser}),
 * problems are collected in a {@link LoadReport} instead of being silently ignored, and a file is
 * skipped entirely if too many of its rows are bad (partial data could give misleading results).</p>
 */
public class MarketDataManager {
    /** A file is skipped when more than this share of its data rows is rejected. */
    static final double MAX_REJECT_RATIO = 0.25;
    /** A close-to-close move larger than this (in %) is accepted but reported as a warning. */
    static final double SUSPICIOUS_MOVE_PERCENT = 50.0;

    private static final Pattern TICKER = Pattern.compile("[A-Za-z][A-Za-z0-9.\\-]{0,9}");
    private static final Pattern YEAR_SUFFIX = Pattern.compile("(.+)_\\d{4}");

    private final Map<String, Stock> stocks = new TreeMap<>();
    private final CsvRowParser rowParser = new CsvRowParser();
    private LoadReport lastReport = new LoadReport();

    /** Loads every .csv file in the folder and returns a report describing the outcome. */
    public LoadReport loadData(String folderPath) {
        stocks.clear();
        LoadReport report = new LoadReport();
        lastReport = report;

        File folder = new File(folderPath);
        if (!folder.isDirectory()) {
            report.add(folderPath, 0, LoadReport.Severity.ERROR, "data folder not found");
            return report;
        }
        File[] files = folder.listFiles((dir, name) -> name.toLowerCase().endsWith(".csv"));
        if (files == null || files.length == 0) {
            report.add(folderPath, 0, LoadReport.Severity.ERROR, "no .csv files found in the data folder");
            return report;
        }
        Arrays.sort(files);

        Map<String, Set<LocalDate>> datesSeen = new TreeMap<>();   // lets AAPL_2024 + AAPL_2025 merge safely
        for (File file : files) {
            report.fileFound();
            loadFile(file, datesSeen, report);
        }
        for (Stock s : stocks.values()) checkForSuspiciousMoves(s, report);
        report.setStocksLoaded(stocks.size());
        return report;
    }

    private void loadFile(File file, Map<String, Set<LocalDate>> datesSeen, LoadReport report) {
        String name = file.getName();
        String ticker = tickerFromFileName(name);
        if (ticker == null) {
            report.add(name, 0, LoadReport.Severity.ERROR,
                    "cannot get a ticker from the file name (use TICKER.csv or TICKER_YYYY.csv); file skipped");
            report.fileSkipped();
            return;
        }

        List<PriceRecord> accepted = new ArrayList<>();
        Set<LocalDate> fileDates = new HashSet<>();
        Set<LocalDate> known = datesSeen.getOrDefault(ticker, new HashSet<>());
        int dataRows = 0, rejected = 0;
        boolean outOfOrder = false;
        LocalDate previousDate = null;

        try (BufferedReader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
            String line = reader.readLine();
            int lineNo = 1;
            if (line == null || line.trim().isEmpty()) {
                report.add(name, 0, LoadReport.Severity.ERROR, "file is empty; file skipped");
                report.fileSkipped();
                return;
            }
            String headerProblem = rowParser.checkHeader(line);
            if (headerProblem != null) {
                report.add(name, 1, LoadReport.Severity.ERROR, "invalid header: " + headerProblem + "; file skipped");
                report.fileSkipped();
                return;
            }

            while ((line = reader.readLine()) != null) {
                lineNo++;
                if (line.trim().isEmpty()) continue;
                dataRows++;
                try {
                    PriceRecord record = rowParser.parse(line);
                    LocalDate d = record.getDate();
                    if (known.contains(d)) {
                        // Same day already loaded from another file of this ticker (overlapping exports):
                        // keep the first copy, warn, and do not count it as a bad row.
                        report.add(name, lineNo, LoadReport.Severity.WARNING,
                                "date " + d + " already loaded for " + ticker + " from another file; row ignored");
                        dataRows--;
                        continue;
                    }
                    if (fileDates.contains(d)) {
                        throw new CsvRowParser.InvalidRowException("duplicate date " + d + " for " + ticker);
                    }
                    if (previousDate != null && d.isBefore(previousDate)) outOfOrder = true;
                    previousDate = d;
                    fileDates.add(d);
                    accepted.add(record);
                } catch (CsvRowParser.InvalidRowException e) {
                    rejected++;
                    report.rowRejected();
                    report.add(name, lineNo, LoadReport.Severity.ERROR, "row rejected - " + e.getMessage());
                }
            }
        } catch (IOException e) {
            // Includes unreadable files and files that are not valid UTF-8 text.
            report.add(name, 0, LoadReport.Severity.ERROR, "could not read file (" + e.getMessage() + "); file skipped");
            report.fileSkipped();
            return;
        }

        if (accepted.isEmpty()) {
            report.add(name, 0, LoadReport.Severity.ERROR, "no valid data rows; file skipped");
            report.fileSkipped();
            return;
        }
        if (rejected > 0 && (double) rejected / dataRows > MAX_REJECT_RATIO) {
            report.add(name, 0, LoadReport.Severity.ERROR, String.format(
                    "%d of %d rows were invalid (more than %.0f%%); file skipped as unreliable",
                    rejected, dataRows, MAX_REJECT_RATIO * 100));
            report.fileSkipped();
            return;
        }
        if (outOfOrder) {
            report.add(name, 0, LoadReport.Severity.WARNING, "rows were not in date order; they have been sorted");
        }
        if (accepted.size() < 2) {
            report.add(name, 0, LoadReport.Severity.WARNING,
                    "only one valid row; daily changes cannot be calculated for this stock");
        }

        Stock stock = stocks.computeIfAbsent(ticker, Stock::new);
        for (PriceRecord r : accepted) stock.addRecord(r);
        stock.finalizeData();
        known.addAll(fileDates);
        datesSeen.put(ticker, known);
        report.fileLoaded(accepted.size());
    }

    /** "NVDA_2025.csv" and "NVDA.csv" both give "NVDA"; returns null if the name is unusable. */
    static String tickerFromFileName(String fileName) {
        String base = fileName.substring(0, fileName.length() - 4);   // strip ".csv"
        java.util.regex.Matcher m = YEAR_SUFFIX.matcher(base);
        if (m.matches()) base = m.group(1);
        return TICKER.matcher(base).matches() ? base.toUpperCase() : null;
    }

    private void checkForSuspiciousMoves(Stock stock, LoadReport report) {
        List<PriceRecord> recs = stock.getRecords();
        for (int i = 1; i < recs.size(); i++) {
            double change = stock.getDailyChangePercent(i);
            if (Math.abs(change) > SUSPICIOUS_MOVE_PERCENT) {
                report.add(stock.getTicker(), 0, LoadReport.Severity.WARNING, String.format(
                        "%s: close changed %+.1f%% in one day (check for a split or bad data)",
                        recs.get(i).getDate(), change));
            }
        }
    }

    public LoadReport getLastReport() { return lastReport; }

    public Stock getStock(String ticker) {
        return ticker == null ? null : stocks.get(ticker.trim().toUpperCase());
    }

    public boolean hasStock(String ticker) { return getStock(ticker) != null; }

    public List<String> getTickers() { return new ArrayList<>(stocks.keySet()); }

    public List<Stock> getAllStocks() { return new ArrayList<>(stocks.values()); }
}
