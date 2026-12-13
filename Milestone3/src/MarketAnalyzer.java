import java.time.LocalDate;
import java.util.List;

/** Performs calculations for a selected date range. */
public class MarketAnalyzer {

    /** Holds the results of one analysis. */
    public static class Result {
        public String ticker;
        public LocalDate start, end;
        public double highestClose, lowestClose, averageClose, periodReturn;
        public double averageVolume;
        public LocalDate bestDay, worstDay;
        public double bestDayChange, worstDayChange;
        public boolean hasDailyChanges;
        // Added in Milestone 3 (extra context for the AI analyst, all calculated in Java):
        public int tradingDays;          // number of trading days in the range
        public int upDays, downDays;     // days that closed above / below the previous close
        public double dailyVolatility;   // sample standard deviation of daily % changes (0 if < 2 changes)
    }

    /**
     * Analyzes the stock between start and end (inclusive). Returns null when there is no data in range.
     *
     * <p>Milestone 3 refactoring: one pass over the selected slice only. Daily percentage changes
     * come from the values {@link Stock} precomputed at load time instead of re-scanning the whole
     * history for every analysis.</p>
     */
    public Result analyze(Stock stock, LocalDate start, LocalDate end) {
        int from = stock.lowerBound(start);
        int to = stock.upperBound(end);
        if (from >= to) return null;
        List<PriceRecord> all = stock.getRecords();

        Result r = new Result();
        r.ticker = stock.getTicker();
        r.start = all.get(from).getDate();
        r.end = all.get(to - 1).getDate();
        r.tradingDays = to - from;
        r.highestClose = Double.NEGATIVE_INFINITY;
        r.lowestClose = Double.POSITIVE_INFINITY;
        r.bestDayChange = Double.NEGATIVE_INFINITY;
        r.worstDayChange = Double.POSITIVE_INFINITY;

        double sumClose = 0, sumVolume = 0;
        int n = 0;                       // number of daily changes seen (Welford's running variance)
        double mean = 0, m2 = 0;

        for (int i = from; i < to; i++) {
            PriceRecord p = all.get(i);
            r.highestClose = Math.max(r.highestClose, p.getClose());
            r.lowestClose = Math.min(r.lowestClose, p.getClose());
            sumClose += p.getClose();
            sumVolume += p.getVolume();

            // Daily change compares with the previous available trading day (even if that day is
            // before the selected start date). The very first record of the file has no previous day.
            if (i == 0) continue;
            double change = stock.getDailyChangePercent(i);
            r.hasDailyChanges = true;
            if (change > r.bestDayChange) { r.bestDayChange = change; r.bestDay = p.getDate(); }
            if (change < r.worstDayChange) { r.worstDayChange = change; r.worstDay = p.getDate(); }
            if (change > 0) r.upDays++;
            else if (change < 0) r.downDays++;
            n++;
            double delta = change - mean;
            mean += delta / n;
            m2 += delta * (change - mean);
        }

        r.averageClose = sumClose / r.tradingDays;
        r.averageVolume = sumVolume / r.tradingDays;
        double first = all.get(from).getClose();
        double last = all.get(to - 1).getClose();
        r.periodReturn = (last - first) / first * 100.0;
        r.dailyVolatility = n > 1 ? Math.sqrt(m2 / (n - 1)) : 0;
        return r;
    }
}
