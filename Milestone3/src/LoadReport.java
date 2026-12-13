import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Summary of one data load: what was loaded, what was skipped, and why. */
public class LoadReport {

    public enum Severity { ERROR, WARNING }

    /** One problem found while loading. line == 0 means the problem concerns the whole file. */
    public static class Issue {
        private final String file;
        private final int line;
        private final Severity severity;
        private final String message;

        Issue(String file, int line, Severity severity, String message) {
            this.file = file;
            this.line = line;
            this.severity = severity;
            this.message = message;
        }

        public String getFile() { return file; }
        public int getLine() { return line; }
        public Severity getSeverity() { return severity; }
        public String getMessage() { return message; }

        @Override
        public String toString() {
            String where = line > 0 ? file + ", line " + line : file;
            return "[" + severity + "] " + where + ": " + message;
        }
    }

    private static final int MAX_STORED_ISSUES = 500;

    private final List<Issue> issues = new ArrayList<>();
    private int issueCount, errorCount, warningCount;
    private int filesFound, filesLoaded, filesSkipped, rowsAccepted, rowsRejected, stocksLoaded;

    void add(String file, int line, Severity severity, String message) {
        issueCount++;
        if (severity == Severity.ERROR) errorCount++; else warningCount++;
        if (issues.size() < MAX_STORED_ISSUES) issues.add(new Issue(file, line, severity, message));
    }

    void fileFound() { filesFound++; }
    void fileLoaded(int accepted) { filesLoaded++; rowsAccepted += accepted; }
    void fileSkipped() { filesSkipped++; }
    void rowRejected() { rowsRejected++; }
    void setStocksLoaded(int n) { stocksLoaded = n; }

    public List<Issue> getIssues() { return Collections.unmodifiableList(issues); }
    public int getIssueCount() { return issueCount; }
    public int getErrorCount() { return errorCount; }
    public int getWarningCount() { return warningCount; }
    public int getFilesFound() { return filesFound; }
    public int getFilesLoaded() { return filesLoaded; }
    public int getFilesSkipped() { return filesSkipped; }
    public int getRowsAccepted() { return rowsAccepted; }
    public int getRowsRejected() { return rowsRejected; }
    public int getStocksLoaded() { return stocksLoaded; }
    public boolean isClean() { return issueCount == 0; }

    /** One-line summary for the start-up message. */
    public String summary() {
        return String.format("%d stock(s) from %d of %d file(s); %,d row(s) accepted, %,d rejected, %d warning(s).",
                stocksLoaded, filesLoaded, filesFound, rowsAccepted, rowsRejected, warningCount);
    }

    /** Full multi-line report for the "Data Load Report" menu option. */
    public String detailed() {
        StringBuilder sb = new StringBuilder();
        sb.append("DATA LOAD REPORT\n");
        sb.append("--------------------------------------------------\n");
        sb.append(String.format("Files found:     %d (loaded %d, skipped %d)%n", filesFound, filesLoaded, filesSkipped));
        sb.append(String.format("Stocks loaded:   %d%n", stocksLoaded));
        sb.append(String.format("Rows accepted:   %,d%n", rowsAccepted));
        sb.append(String.format("Rows rejected:   %,d%n", rowsRejected));
        sb.append(String.format("Issues:          %d error(s), %d warning(s)%n", errorCount, warningCount));
        if (issues.isEmpty()) {
            sb.append("\nNo problems found: every file and row passed validation.\n");
        } else {
            sb.append("\n");
            for (Issue i : issues) sb.append(i).append('\n');
            if (issueCount > issues.size()) {
                sb.append("... and ").append(issueCount - issues.size()).append(" more issue(s) not shown.\n");
            }
        }
        return sb.toString();
    }
}
