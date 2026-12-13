import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Scanner;

/** Console input helpers (extracted from Main in Milestone 3 so Main only deals with menu logic). */
public class ConsoleInput {
    private static final DateTimeFormatter US_DATE =
            DateTimeFormatter.ofPattern("M/d/uuuu").withResolverStyle(ResolverStyle.STRICT);

    private final Scanner in = new Scanner(System.in);

    public String readLine(String prompt) {
        System.out.print(prompt);
        return in.hasNextLine() ? in.nextLine().trim() : "0";
    }

    public double askDouble(String prompt, double defaultValue) {
        while (true) {
            String text = readLine(prompt);
            if (text.isEmpty()) return defaultValue;
            try {
                return Double.parseDouble(text.replace(",", ""));
            } catch (NumberFormatException e) {
                System.out.println("Please enter a number.");
            }
        }
    }

    /** Accepts yyyy-MM-dd or MM/dd/yyyy. Throws DateTimeParseException for anything else. */
    public static LocalDate parseDate(String text) {
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException first) {
            return LocalDate.parse(text, US_DATE);
        }
    }

    /**
     * Asks for a start and end date. Enter = earliest / latest. Returns null on invalid input.
     * When {@code s} is null (market-wide screens) the full range is unlimited.
     */
    public LocalDate[] askDateRange(Stock s) {
        LocalDate minDate = LocalDate.MIN, maxDate = LocalDate.MAX;
        if (s != null) {
            minDate = s.getFirstRecord().getDate();
            maxDate = s.getLatestRecord().getDate();
            System.out.println("Data available: " + minDate + " to " + maxDate);
        }
        try {
            String a = readLine("Start date (yyyy-MM-dd or MM/dd/yyyy, Enter = earliest): ");
            String b = readLine("End date (yyyy-MM-dd or MM/dd/yyyy, Enter = latest): ");
            LocalDate start = a.isEmpty() ? minDate : parseDate(a);
            LocalDate end = b.isEmpty() ? maxDate : parseDate(b);
            if (start.isAfter(end)) {
                System.out.println("Start date must be on or before the end date.");
                return null;
            }
            return new LocalDate[]{start, end};
        } catch (DateTimeParseException e) {
            System.out.println("Invalid date. Use yyyy-MM-dd or MM/dd/yyyy, e.g. 2025-03-31 or 03/31/2025.");
            return null;
        }
    }
}
