import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Stores a ticker symbol and its historical records.
 *
 * <p>Milestone 3 refactoring: once the records are loaded, {@link #finalizeData()} sorts them
 * and computes every day's percentage change <b>once</b>. Date-range queries use binary search
 * and daily changes are read back in O(1), so no caller has to rescan the whole history.</p>
 */
public class Stock {
    private final String ticker;
    private final List<PriceRecord> records = new ArrayList<>();
    /** dailyChange[i] = % change of records[i].close versus records[i-1].close (NaN for i = 0). */
    private double[] dailyChange = new double[0];
    private boolean prepared = true;

    public Stock(String ticker) {
        this.ticker = ticker.toUpperCase();
    }

    public String getTicker() { return ticker; }

    /** Adds a record. Call {@link #finalizeData()} after loading (done lazily if you forget). */
    public void addRecord(PriceRecord record) {
        records.add(record);
        prepared = false;
    }

    /** Sorts the records by date and precomputes the daily percentage changes. */
    public void finalizeData() {
        records.sort(Comparator.comparing(PriceRecord::getDate));
        dailyChange = new double[records.size()];
        for (int i = 0; i < dailyChange.length; i++) {
            if (i == 0) {
                dailyChange[i] = Double.NaN;
            } else {
                double prev = records.get(i - 1).getClose();
                dailyChange[i] = (records.get(i).getClose() - prev) / prev * 100.0;
            }
        }
        prepared = true;
    }

    private void ensurePrepared() {
        if (!prepared) finalizeData();
    }

    /** Read-only view of all records, oldest first. */
    public List<PriceRecord> getRecords() {
        ensurePrepared();
        return Collections.unmodifiableList(records);
    }

    public int size() { return records.size(); }

    /** Index of the first record with date >= the given date (binary search; size() if none). */
    public int lowerBound(LocalDate date) {
        ensurePrepared();
        int lo = 0, hi = records.size();
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (records.get(mid).getDate().isBefore(date)) lo = mid + 1; else hi = mid;
        }
        return lo;
    }

    /** Index of the first record with date > the given date (binary search; size() if none). */
    public int upperBound(LocalDate date) {
        ensurePrepared();
        int lo = 0, hi = records.size();
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (records.get(mid).getDate().isAfter(date)) hi = mid; else lo = mid + 1;
        }
        return lo;
    }

    /** Records with start <= date <= end (inclusive), as a read-only view. */
    public List<PriceRecord> getRecordsBetween(LocalDate start, LocalDate end) {
        ensurePrepared();
        int from = lowerBound(start);
        int to = upperBound(end);
        if (from >= to) return Collections.emptyList();
        return Collections.unmodifiableList(records.subList(from, to));
    }

    /**
     * Percentage change of the close at {@code index} versus the previous available trading day.
     * Returns NaN for index 0 (there is no previous day).
     */
    public double getDailyChangePercent(int index) {
        ensurePrepared();
        return dailyChange[index];
    }

    public PriceRecord getFirstRecord() {
        ensurePrepared();
        return records.isEmpty() ? null : records.get(0);
    }

    public PriceRecord getLatestRecord() {
        ensurePrepared();
        return records.isEmpty() ? null : records.get(records.size() - 1);
    }

    /** Latest close compared with the previous available close, in percent. */
    public double getLatestChangePercent() {
        ensurePrepared();
        return records.size() < 2 ? 0 : dailyChange[records.size() - 1];
    }
}
