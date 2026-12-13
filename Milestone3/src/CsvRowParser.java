import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.regex.Pattern;

/**
 * Validates and parses single CSV rows. Every rule lives here so the rest of the program can
 * trust that a {@link PriceRecord} it receives is well-formed.
 *
 * <p>Rules: exactly six non-empty fields; ISO date (yyyy-MM-dd) between 1900 and today;
 * plain decimal numbers only (no NaN, Infinity, exponents, or suffixes like "1.5d");
 * prices greater than zero; volume a non-negative whole number; and low &lt;= open, close &lt;= high.</p>
 */
public class CsvRowParser {

    /** Thrown for a row that fails validation; the message explains why. */
    public static class InvalidRowException extends Exception {
        private static final long serialVersionUID = 1L;
        public InvalidRowException(String message) { super(message); }
    }

    public static final String[] EXPECTED_HEADER = {"Date", "Open", "High", "Low", "Close", "Volume"};

    private static final Pattern PRICE = Pattern.compile("\\d{1,9}(\\.\\d{1,8})?");
    private static final Pattern VOLUME = Pattern.compile("\\d{1,15}(\\.0+)?");
    private static final LocalDate EARLIEST_DATE = LocalDate.of(1900, 1, 1);

    /** Returns null if the header is acceptable, otherwise a description of what is wrong. */
    public String checkHeader(String headerLine) {
        String[] cols = headerLine.replace("\uFEFF", "").split(",", -1);
        if (cols.length != EXPECTED_HEADER.length) {
            return "header has " + cols.length + " column(s), expected " + EXPECTED_HEADER.length
                    + " (" + String.join(",", EXPECTED_HEADER) + ")";
        }
        for (int i = 0; i < cols.length; i++) {
            if (!cols[i].trim().equalsIgnoreCase(EXPECTED_HEADER[i])) {
                return "column " + (i + 1) + " is '" + cols[i].trim() + "', expected '" + EXPECTED_HEADER[i] + "'";
            }
        }
        return null;
    }

    /** Parses one data row or throws {@link InvalidRowException} describing the first problem found. */
    public PriceRecord parse(String line) throws InvalidRowException {
        String[] p = line.split(",", -1);
        if (p.length != 6) {
            throw new InvalidRowException("expected 6 fields but found " + p.length);
        }
        for (int i = 0; i < p.length; i++) {
            p[i] = p[i].trim();
            if (p[i].isEmpty()) {
                throw new InvalidRowException("field '" + EXPECTED_HEADER[i] + "' is empty");
            }
        }

        LocalDate date = parseDate(p[0]);
        double open = parsePrice(p[1], "Open");
        double high = parsePrice(p[2], "High");
        double low = parsePrice(p[3], "Low");
        double close = parsePrice(p[4], "Close");
        long volume = parseVolume(p[5]);

        if (low > high) {
            throw new InvalidRowException("Low (" + p[3] + ") is greater than High (" + p[2] + ")");
        }
        if (open < low || open > high) {
            throw new InvalidRowException("Open (" + p[1] + ") is outside the Low-High range");
        }
        if (close < low || close > high) {
            throw new InvalidRowException("Close (" + p[4] + ") is outside the Low-High range");
        }
        return new PriceRecord(date, open, high, low, close, volume);
    }

    private LocalDate parseDate(String text) throws InvalidRowException {
        LocalDate date;
        try {
            date = LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            throw new InvalidRowException("invalid date '" + text + "' (expected yyyy-MM-dd)");
        }
        if (date.isBefore(EARLIEST_DATE)) {
            throw new InvalidRowException("date " + date + " is before " + EARLIEST_DATE);
        }
        if (date.isAfter(LocalDate.now())) {
            throw new InvalidRowException("date " + date + " is in the future");
        }
        return date;
    }

    private double parsePrice(String text, String column) throws InvalidRowException {
        if (!PRICE.matcher(text).matches()) {
            throw new InvalidRowException(column + " '" + text + "' is not a valid positive number");
        }
        double value = Double.parseDouble(text);
        if (value <= 0) {
            throw new InvalidRowException(column + " must be greater than zero (found " + text + ")");
        }
        return value;
    }

    private long parseVolume(String text) throws InvalidRowException {
        if (!VOLUME.matcher(text).matches()) {
            throw new InvalidRowException("Volume '" + text + "' is not a valid non-negative whole number");
        }
        int dot = text.indexOf('.');
        return Long.parseLong(dot >= 0 ? text.substring(0, dot) : text);
    }
}
