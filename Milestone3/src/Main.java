import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Text-based user interface for the Mini Market Terminal. */
public class Main {
    private static final ConsoleInput console = new ConsoleInput();
    private static final MarketDataManager manager = new MarketDataManager();
    private static final MarketAnalyzer analyzer = new MarketAnalyzer();
    private static final StockComparator comparator = new StockComparator();
    private static final MarketScreener screener = new MarketScreener();
    private static Watchlist watchlist;
    private static AiStockAnalyst aiAnalyst;   // created on first use (Milestone 3)

    public static void main(String[] args) {
        String dataFolder = args.length > 0 ? args[0] : "data";
        LoadReport report = manager.loadData(dataFolder);
        if (report.getStocksLoaded() == 0) {
            System.out.println("No usable stock data found in folder '" + dataFolder + "'.");
            System.out.println("Keep the data folder in the project root (or pass its path as an argument).");
            System.out.println();
            System.out.println(report.detailed());
            return;
        }
        watchlist = new Watchlist();
        System.out.println("Loaded " + report.summary());
        System.out.println("Stocks: " + manager.getTickers());
        if (!report.isClean()) {
            System.out.println("Some data problems were found. Choose option 9 to see the Data Load Report.");
        }

        boolean running = true;
        while (running) {
            printMenu();
            switch (console.readLine("Select an option: ")) {
                case "1": searchStock(); break;
                case "2": viewHistoricalData(); break;
                case "3": analyzeStock(); break;
                case "4": compareStocks(); break;
                case "5": watchlist.display(manager); break;
                case "6": manageWatchlist(); break;
                case "7": sortAndFilter(); break;
                case "8": aiStockAnalyst(); break;
                case "9": System.out.println(); System.out.println(manager.getLastReport().detailed()); break;
                case "0": running = false; break;
                default: System.out.println("Invalid option. Please try again.");
            }
        }
        System.out.println("Goodbye!");
    }

    private static void printMenu() {
        System.out.println();
        System.out.println("================================================");
        System.out.println("MINI MARKET TERMINAL");
        System.out.println("================================================");
        System.out.println("1. Search Stock");
        System.out.println("2. View Historical Data");
        System.out.println("3. Analyze Stock");
        System.out.println("4. Compare Stocks");
        System.out.println("5. View Watchlist");
        System.out.println("6. Manage Watchlist");
        System.out.println("7. Sort & Filter Market");
        System.out.println("8. AI Stock Analyst");
        System.out.println("9. Data Load Report");
        System.out.println("0. Exit");
    }

    // ---------- menu actions ----------

    private static void searchStock() {
        Stock s = askStock("Enter ticker symbol: ");
        if (s == null) return;
        PriceRecord first = s.getFirstRecord();
        PriceRecord last = s.getLatestRecord();
        System.out.println();
        System.out.println("Ticker: " + s.getTicker());
        System.out.println("Records: " + s.getRecords().size() + " (" + first.getDate() + " to " + last.getDate() + ")");
        System.out.printf("Latest close: $%.2f (%+.2f%%)%n", last.getClose(), s.getLatestChangePercent());
        System.out.println("On watchlist: " + (watchlist.contains(s.getTicker()) ? "yes" : "no"));
    }

    private static void viewHistoricalData() {
        Stock s = askStock("Enter ticker symbol: ");
        if (s == null) return;
        LocalDate[] range = console.askDateRange(s);
        if (range == null) return;

        List<PriceRecord> records = new ArrayList<>(s.getRecordsBetween(range[0], range[1]));
        if (records.isEmpty()) {
            System.out.println("No records in that period.");
            return;
        }
        System.out.println("Sort by: 1) Date  2) Close price  3) Volume  (Enter = date)");
        String choice = console.readLine("Choice: ");
        boolean desc = false;
        if (choice.equals("2") || choice.equals("3")) {
            desc = console.readLine("Highest first? (y/n): ").equalsIgnoreCase("y");
        } else {
            desc = console.readLine("Newest first? (y/n): ").equalsIgnoreCase("y");
        }
        final boolean descending = desc;
        if (choice.equals("2")) {
            records.sort((a, b) -> Double.compare(a.getClose(), b.getClose()));
        } else if (choice.equals("3")) {
            records.sort((a, b) -> Long.compare(a.getVolume(), b.getVolume()));
        } else {
            records.sort((a, b) -> a.getDate().compareTo(b.getDate()));
        }
        if (descending) java.util.Collections.reverse(records);

        System.out.println();
        for (PriceRecord r : records) System.out.println(r);
        System.out.println(records.size() + " record(s).");
    }

    private static void analyzeStock() {
        Stock s = askStock("Enter ticker symbol: ");
        if (s == null) return;
        LocalDate[] range = console.askDateRange(s);
        if (range == null) return;

        MarketAnalyzer.Result r = analyzer.analyze(s, range[0], range[1]);
        if (r == null) {
            System.out.println("No records in that period.");
            return;
        }
        System.out.println();
        System.out.println("Ticker: " + r.ticker);
        System.out.println("Period: " + r.start + " - " + r.end);
        System.out.printf("Highest Closing Price: $%.2f%n", r.highestClose);
        System.out.printf("Lowest Closing Price: $%.2f%n", r.lowestClose);
        System.out.printf("Average Closing Price: $%.2f%n", r.averageClose);
        System.out.printf("Price Change: %+.2f%%%n", r.periodReturn);
        System.out.printf("Average Trading Volume: %,d%n", Math.round(r.averageVolume));
        if (r.hasDailyChanges) {
            System.out.printf("Best Trading Day: %s (%+.2f%%)%n", r.bestDay, r.bestDayChange);
            System.out.printf("Worst Trading Day: %s (%+.2f%%)%n", r.worstDay, r.worstDayChange);
        }
    }

    private static void compareStocks() {
        System.out.println("Available: " + manager.getTickers());
        String line = console.readLine("Enter at least two tickers separated by spaces or commas: ");
        List<Stock> chosen = new ArrayList<>();
        for (String t : line.split("[,\\s]+")) {
            if (t.isEmpty()) continue;
            Stock s = manager.getStock(t);
            if (s == null) {
                System.out.println("Unknown ticker: " + t.toUpperCase());
                return;
            }
            if (!chosen.contains(s)) chosen.add(s);
        }
        if (chosen.size() < 2) {
            System.out.println("Please choose at least two different stocks.");
            return;
        }
        LocalDate[] range = console.askDateRange(chosen.get(0));
        if (range == null) return;
        comparator.compare(chosen, range[0], range[1]);
    }

    private static void manageWatchlist() {
        System.out.println("1. Add stock  2. Remove stock  0. Back");
        String choice = console.readLine("Select: ");
        if (choice.equals("1")) {
            Stock s = askStock("Ticker to add: ");
            if (s == null) return;
            System.out.println(watchlist.add(s.getTicker())
                    ? s.getTicker() + " added to watchlist."
                    : s.getTicker() + " is already on your watchlist.");
        } else if (choice.equals("2")) {
            String t = console.readLine("Ticker to remove: ");
            System.out.println(watchlist.remove(t)
                    ? t.toUpperCase() + " removed from watchlist."
                    : t.toUpperCase() + " is not on your watchlist.");
        }
    }

    private static void sortAndFilter() {
        LocalDate[] range = console.askDateRange(null);
        if (range == null) return;
        List<MarketScreener.Row> rows = screener.buildRows(manager, range[0], range[1]);

        System.out.println("Filter (press Enter to skip any):");
        double minPrice = console.askDouble("  Minimum price: ", 0);
        double maxPrice = console.askDouble("  Maximum price: ", Double.MAX_VALUE);
        double minVolume = console.askDouble("  Minimum average volume: ", 0);
        rows = screener.filter(rows, minPrice, maxPrice, minVolume);

        System.out.println("Sort by: 1) Ticker  2) Price  3) % Change  4) Volume");
        String choice = console.readLine("Choice (Enter = ticker): ");
        int sortBy = choice.matches("[1-4]") ? Integer.parseInt(choice) : 1;
        boolean ascending = !console.readLine("Highest/Z first? (y/n): ").equalsIgnoreCase("y");
        screener.sort(rows, sortBy, ascending);
        screener.display(rows);
    }

    /** Milestone 3 (Option 1): Java calculates the statistics, then the AI explains them. */
    private static void aiStockAnalyst() {
        Stock s = askStock("Enter ticker symbol: ");
        if (s == null) return;
        LocalDate[] range = console.askDateRange(s);
        if (range == null) return;

        MarketAnalyzer.Result r = analyzer.analyze(s, range[0], range[1]);
        if (r == null) {
            System.out.println("No records in that period.");
            return;
        }

        // Step 1: statistics calculated by Java. This exact block is what the AI receives.
        System.out.println();
        System.out.println("CALCULATED STATISTICS (from local data, calculated by this program)");
        System.out.println("--------------------------------------------------");
        System.out.print(AnalysisPromptBuilder.formatStatistics(r));

        if (!OpenAiClient.isConfigured()) {
            System.out.println();
            System.out.println("AI analysis is unavailable: the OPENAI_API_KEY environment variable is not set.");
            System.out.println("See the README for setup. All other features still work.");
            return;
        }
        if (!console.readLine("\nSend these statistics to the AI for an explanation? (y/n): ").equalsIgnoreCase("y")) {
            return;
        }

        // Step 2: the AI interprets (never replaces) the calculations.
        if (aiAnalyst == null) aiAnalyst = new AiStockAnalyst(new OpenAiClient());
        System.out.println("Asking the AI model... (this can take a few seconds)");
        try {
            String analysis = aiAnalyst.analyze(r);
            System.out.println();
            System.out.println("AI ANALYSIS (generated by AI - source: AI model, not the local data)");
            System.out.println("--------------------------------------------------");
            System.out.println(analysis);
            System.out.println("--------------------------------------------------");
            System.out.println("AI text interprets the statistics above. It is not investment advice.");
        } catch (AiException e) {
            System.out.println("AI analysis failed: " + e.getMessage());
        }
    }

    // ---------- input helpers ----------

    private static Stock askStock(String prompt) {
        System.out.println("Available: " + manager.getTickers());
        String t = console.readLine(prompt);
        Stock s = manager.getStock(t);
        if (s == null) System.out.println("Ticker '" + t.toUpperCase() + "' not found.");
        return s;
    }
}
