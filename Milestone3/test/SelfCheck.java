import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

/**
 * Dependency-free self-check (no JUnit needed). Run from the project folder:
 *   javac -cp out -d out-test test/SelfCheck.java && java -cp out:out-test SelfCheck
 * Exits with status 1 if any check fails. It never calls the real OpenAI API.
 */
public class SelfCheck {
    private static int passed = 0, failed = 0;

    static void check(String name, boolean ok) {
        if (ok) { passed++; System.out.println("  PASS  " + name); }
        else    { failed++; System.out.println("  FAIL  " + name); }
    }

    public static void main(String[] args) throws Exception {
        testRealDataLoads();
        testCsvValidation();
        testDailyChangeCache();
        testAnalyzerAgainstBruteForce();
        testAiLayerWithFakeClient();
        System.out.printf("%n%d passed, %d failed%n", passed, failed);
        if (failed > 0) System.exit(1);
    }

    // ---------- helpers ----------

    static Path tempDir() throws IOException { return Files.createTempDirectory("cappystonks-test"); }

    static void write(Path dir, String name, String... lines) throws IOException {
        Files.write(dir.resolve(name), String.join("\n", lines).getBytes(StandardCharsets.UTF_8));
    }

    static final String HEADER = "Date,Open,High,Low,Close,Volume";

    static boolean anyIssue(LoadReport r, String text) {
        for (LoadReport.Issue i : r.getIssues()) if (i.getMessage().contains(text)) return true;
        return false;
    }

    // ---------- tests ----------

    static void testRealDataLoads() {
        System.out.println("Real data set");
        MarketDataManager m = new MarketDataManager();
        LoadReport r = m.loadData("data");
        check("10 stocks loaded", r.getStocksLoaded() == 10);
        check("all 2,500 rows accepted, none rejected", r.getRowsAccepted() == 2500 && r.getRowsRejected() == 0);
        check("no issues reported for the clean data set", r.isClean());
        check("ticker is NVDA, not NVDA_2025", m.hasStock("NVDA") && !m.hasStock("NVDA_2025"));
        check("missing folder reported, nothing loaded",
                new MarketDataManager().loadData("no-such-folder").getStocksLoaded() == 0);
    }

    static void testCsvValidation() throws IOException {
        System.out.println("CSV validation");
        Path d = tempDir();
        String good1 = "2025-01-02,10,12,9,11,1000";
        String good2 = "2025-01-03,11,13,10,12,1500";
        write(d, "OKAY.csv", HEADER, good1, good2);
        write(d, "BADHDR.csv", "Date,Open,High,Low,Close", good1);
        write(d, "EMPTY.csv", "");
        write(d, "NOHEADER.csv", good1, good2);
        write(d, "not a ticker!.csv", HEADER, good1);
        write(d, "MOSTBAD_2025.csv", HEADER, good1, "garbage", "also,bad", "2025-01-06,1,2");
        // One file with many kinds of bad rows mixed with enough good ones to be kept
        StringBuilder many = new StringBuilder(HEADER + "\n");
        for (int day = 0; day < 60; day++) many.append(String.format("%s,10,12,9,11,1000%n", LocalDate.of(2025, 1, 1).plusDays(day)));
        many.append("2025-02-30,10,12,9,11,1000\n");     // impossible date
        many.append("2025-03-01,NaN,12,9,11,1000\n");    // NaN
        many.append("2025-03-02,10,12,9,-11,1000\n");    // negative price
        many.append("2025-03-03,10,9,12,11,1000\n");     // low > high
        many.append("2025-03-04,20,12,9,11,1000\n");     // open outside range
        many.append("2025-03-05,10,12,9,11,-5\n");       // negative volume
        many.append("2025-03-06,10,12,9,11,1e3\n");      // exponent not allowed
        many.append("2025-03-07,10,12,9,,1000\n");       // empty field
        many.append("2025-03-08,10,12,9,11,1000,extra\n"); // too many fields
        many.append("2025-02-02,10,12,9,11,1000\n");     // duplicate date (already in this file)
        many.append("2999-01-01,10,12,9,11,1000\n");     // future date
        write(d, "MANY.csv", many.toString().split("\n"));
        write(d, "SPLIT.csv", HEADER, "2025-01-02,100,100,100,100,1", "2025-01-03,10,10,10,10,1");

        MarketDataManager m = new MarketDataManager();
        LoadReport r = m.loadData(d.toString());
        check("valid file loaded", m.hasStock("OKAY") && m.getStock("OKAY").size() == 2);
        check("bad header -> file skipped", !m.hasStock("BADHDR") && anyIssue(r, "invalid header"));
        check("empty file -> skipped", !m.hasStock("EMPTY") && anyIssue(r, "file is empty"));
        check("missing header -> skipped", !m.hasStock("NOHEADER"));
        check("unusable file name -> skipped", anyIssue(r, "cannot get a ticker"));
        check("file with mostly bad rows -> skipped as unreliable", !m.hasStock("MOSTBAD") && anyIssue(r, "skipped as unreliable"));
        Stock many2 = m.getStock("MANY");
        check("MANY: only the 60 valid rows kept", many2 != null && many2.size() == 60);
        check("rejects impossible date", anyIssue(r, "invalid date '2025-02-30'"));
        check("rejects NaN", anyIssue(r, "'NaN' is not a valid"));
        check("rejects negative price", anyIssue(r, "Close '-11'"));
        check("rejects low > high", anyIssue(r, "is greater than High"));
        check("rejects open outside range", anyIssue(r, "Open (20) is outside"));
        check("rejects negative volume", anyIssue(r, "Volume '-5'"));
        check("rejects exponent notation", anyIssue(r, "Volume '1e3'"));
        check("rejects empty field", anyIssue(r, "field 'Close' is empty"));
        check("rejects wrong field count", anyIssue(r, "expected 6 fields but found 7"));
        check("rejects duplicate date", anyIssue(r, "duplicate date 2025-02-02"));
        check("rejects future date", anyIssue(r, "in the future"));
        check("issues carry line numbers", r.getIssues().stream().anyMatch(i -> i.getLine() == 62));
        check("90% price drop is accepted but flagged", m.hasStock("SPLIT")
                && r.getIssues().stream().anyMatch(i -> i.getSeverity() == LoadReport.Severity.WARNING && i.getMessage().contains("check for a split")));
        check("report counts rows", r.getRowsRejected() > 10 && r.getErrorCount() > 10);

        // merging two years of the same ticker
        Path d2 = tempDir();
        write(d2, "ABC_2024.csv", HEADER, "2024-12-30,10,12,9,11,1000", "2024-12-31,11,13,10,12,1000");
        write(d2, "ABC_2025.csv", HEADER, "2024-12-31,11,13,10,12,1000", "2025-01-02,12,14,11,13,1000");
        MarketDataManager m2 = new MarketDataManager();
        LoadReport r2 = m2.loadData(d2.toString());
        check("two files for one ticker merge (3 unique days)", m2.getStock("ABC").size() == 3);
        check("overlapping date across files: warned, ignored, not counted as a bad row", r2.getRowsRejected() == 0 && anyIssue(r2, "already loaded for ABC"));
        check("merged stock has sorted, correct daily change", Math.abs(m2.getStock("ABC").getDailyChangePercent(2) - (13.0 - 12.0) / 12.0 * 100) < 1e-9);

        // out-of-order rows get sorted with a warning
        Path d3 = tempDir();
        write(d3, "ZZZ.csv", HEADER, "2025-01-03,11,13,10,12,1000", "2025-01-02,10,12,9,11,1000");
        MarketDataManager m3 = new MarketDataManager();
        LoadReport r3 = m3.loadData(d3.toString());
        check("out-of-order rows sorted + warned", m3.getStock("ZZZ").getFirstRecord().getDate().equals(LocalDate.of(2025, 1, 2))
                && anyIssue(r3, "not in date order"));
    }

    static void testDailyChangeCache() {
        System.out.println("Daily change cache");
        MarketDataManager m = new MarketDataManager();
        m.loadData("data");
        boolean same = true;
        for (Stock s : m.getAllStocks()) {
            List<PriceRecord> recs = s.getRecords();
            if (!Double.isNaN(s.getDailyChangePercent(0))) same = false;
            for (int i = 1; i < recs.size(); i++) {
                double expect = (recs.get(i).getClose() - recs.get(i - 1).getClose()) / recs.get(i - 1).getClose() * 100.0;
                if (Math.abs(expect - s.getDailyChangePercent(i)) > 1e-12) same = false;
            }
        }
        check("cached changes equal direct calculation for every record of every stock", same);
        Stock nv = m.getStock("NVDA");
        check("binary-search bounds: lowerBound/upperBound", nv.lowerBound(LocalDate.of(2025, 1, 1)) == 0
                && nv.upperBound(LocalDate.of(2025, 12, 31)) == nv.size()
                && nv.getRecordsBetween(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 1, 1)).isEmpty());
        check("range query returns only in-range days", nv.getRecordsBetween(LocalDate.of(2025, 3, 3), LocalDate.of(2025, 3, 7))
                .stream().allMatch(p -> !p.getDate().isBefore(LocalDate.of(2025, 3, 3)) && !p.getDate().isAfter(LocalDate.of(2025, 3, 7))));
    }

    static void testAnalyzerAgainstBruteForce() {
        System.out.println("Analyzer");
        MarketDataManager m = new MarketDataManager();
        m.loadData("data");
        MarketAnalyzer an = new MarketAnalyzer();
        boolean ok = true;
        LocalDate[][] ranges = {
            {LocalDate.of(2025, 1, 1), LocalDate.of(2025, 3, 31)},
            {LocalDate.of(2025, 6, 10), LocalDate.of(2025, 6, 10)},
            {LocalDate.of(2025, 1, 2), LocalDate.of(2025, 12, 31)},
            {LocalDate.of(2025, 11, 20), LocalDate.of(2026, 5, 1)}};
        for (Stock s : m.getAllStocks()) {
            for (LocalDate[] rg : ranges) {
                MarketAnalyzer.Result r = an.analyze(s, rg[0], rg[1]);
                // brute force straight from the raw list, the way Milestone 2 did it
                List<PriceRecord> all = s.getRecords();
                double hi = -1e18, lo = 1e18, sum = 0, vol = 0, best = -1e18, worst = 1e18; int n = 0;
                PriceRecord first = null, last = null; LocalDate bestD = null, worstD = null;
                for (int i = 0; i < all.size(); i++) {
                    PriceRecord p = all.get(i);
                    if (p.getDate().isBefore(rg[0]) || p.getDate().isAfter(rg[1])) continue;
                    if (first == null) first = p;
                    last = p; n++;
                    hi = Math.max(hi, p.getClose()); lo = Math.min(lo, p.getClose());
                    sum += p.getClose(); vol += p.getVolume();
                    if (i > 0) {
                        double c = (p.getClose() - all.get(i - 1).getClose()) / all.get(i - 1).getClose() * 100;
                        if (c > best) { best = c; bestD = p.getDate(); }
                        if (c < worst) { worst = c; worstD = p.getDate(); }
                    }
                }
                if (n == 0) { if (r != null) ok = false; continue; }
                if (r == null || r.tradingDays != n
                        || Math.abs(r.highestClose - hi) > 1e-9 || Math.abs(r.lowestClose - lo) > 1e-9
                        || Math.abs(r.averageClose - sum / n) > 1e-9 || Math.abs(r.averageVolume - vol / n) > 1e-3
                        || Math.abs(r.periodReturn - (last.getClose() - first.getClose()) / first.getClose() * 100) > 1e-9
                        || !r.bestDay.equals(bestD) || !r.worstDay.equals(worstD)
                        || Math.abs(r.bestDayChange - best) > 1e-9 || Math.abs(r.worstDayChange - worst) > 1e-9) ok = false;
            }
        }
        check("single-pass analysis matches brute force (10 stocks x 4 ranges, incl. empty range)", ok);
        MarketAnalyzer.Result one = an.analyze(m.getStock("AAPL"), LocalDate.of(2025, 6, 10), LocalDate.of(2025, 6, 10));
        check("one-day range works (volatility 0, 1 trading day)", one.tradingDays == 1 && one.dailyVolatility == 0);
        MarketAnalyzer.Result full = an.analyze(m.getStock("AAPL"), LocalDate.MIN, LocalDate.MAX);
        check("up + down days <= daily changes", full.upDays + full.downDays <= full.tradingDays - 1 && full.dailyVolatility > 0);
    }

    static void testAiLayerWithFakeClient() {
        System.out.println("AI layer (fake client, no network)");
        MarketDataManager m = new MarketDataManager();
        m.loadData("data");
        MarketAnalyzer.Result r = new MarketAnalyzer().analyze(m.getStock("NVDA"), LocalDate.of(2025, 1, 1), LocalDate.of(2025, 3, 31));

        String block = AnalysisPromptBuilder.formatStatistics(r);
        check("statistics block has ticker, period, return, best/worst day",
                block.contains("Ticker: NVDA") && block.contains("2025-01-02 to 2025-03-31")
                && block.contains("-21.64%") && block.contains("Best Trading Day: 2025-01-28") && block.contains("Worst Trading Day: 2025-01-27"));
        check("statistics block contains no NaN/Infinity", !block.contains("NaN") && !block.contains("Infinity"));

        final String[] seen = new String[2];
        AiClient fake = (instructions, input) -> { seen[0] = instructions; seen[1] = input; return "FAKE ANALYSIS"; };
        try {
            String out = new AiStockAnalyst(fake).analyze(r);
            check("analyst returns the client's text", out.equals("FAKE ANALYSIS"));
            check("input sent to AI is the Java-calculated statistics", seen[1].contains(block));
            check("instructions forbid advice, recalculation and outside knowledge",
                    seen[0].contains("Do not recalculate") && seen[0].contains("investment advice") && seen[0].contains("outside knowledge"));
        } catch (AiException e) { check("analyst with fake client", false); }

        AiClient failing = (i, in) -> { throw new AiException("boom"); };
        try { new AiStockAnalyst(failing).analyze(r); check("client failure propagates as AiException", false); }
        catch (AiException e) { check("client failure propagates as AiException", e.getMessage().equals("boom")); }
        try { new AiStockAnalyst(fake).analyze(null); check("null statistics rejected", false); }
        catch (AiException e) { check("null statistics rejected", true); }
    }
}
