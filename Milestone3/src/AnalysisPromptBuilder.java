/**
 * Turns the statistics calculated by {@link MarketAnalyzer} into the text sent to the AI model.
 * Keeping this in its own class makes "what information is provided to the AI" easy to see and change.
 */
public class AnalysisPromptBuilder {

    /** Instructions that define the AI's role and limits. */
    public static final String INSTRUCTIONS =
            "You are a market-data explainer inside a student Java application. "
          + "You will receive statistics that the application has ALREADY calculated for one stock over one period. "
          + "Interpret and explain them in plain English for a beginner.\n"
          + "Rules:\n"
          + "- Use only the numbers provided. Do not recalculate them, and do not invent or estimate other figures.\n"
          + "- Do not use outside knowledge about the company, the news, or the market, and do not predict the future.\n"
          + "- Do not give investment advice or say whether to buy, sell, or hold.\n"
          + "- Note briefly that the analysis covers only the selected period.\n"
          + "- Write three short paragraphs: (1) overall trend, (2) price variation and volatility, "
          + "(3) notable days and trading volume. About 150 to 220 words in total.\n"
          + "- Plain text only: no markdown, bullet points, or headings.";

    /** The statistics block, formatted exactly as it is shown to the user and sent to the AI. */
    public static String formatStatistics(MarketAnalyzer.Result r) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("Ticker: %s%n", r.ticker));
        sb.append(String.format("Period: %s to %s (%d trading days)%n", r.start, r.end, r.tradingDays));
        sb.append(String.format("Period Return (first close to last close): %+.2f%%%n", r.periodReturn));
        sb.append(String.format("Average Closing Price: $%.2f%n", r.averageClose));
        sb.append(String.format("Highest Closing Price: $%.2f%n", r.highestClose));
        sb.append(String.format("Lowest Closing Price: $%.2f%n", r.lowestClose));
        double rangePct = r.lowestClose > 0 ? (r.highestClose - r.lowestClose) / r.lowestClose * 100.0 : 0;
        sb.append(String.format("Closing Price Range (highest minus lowest): $%.2f (%.2f%% of the lowest close)%n",
                r.highestClose - r.lowestClose, rangePct));
        sb.append(String.format("Average Daily Trading Volume: %,d shares%n", Math.round(r.averageVolume)));
        if (r.hasDailyChanges) {
            sb.append(String.format("Best Trading Day: %s (%+.2f%% vs previous close)%n", r.bestDay, r.bestDayChange));
            sb.append(String.format("Worst Trading Day: %s (%+.2f%% vs previous close)%n", r.worstDay, r.worstDayChange));
            sb.append(String.format("Days closing up: %d, days closing down: %d%n", r.upDays, r.downDays));
            sb.append(String.format("Daily Volatility (standard deviation of daily %% changes): %.2f%%%n", r.dailyVolatility));
        }
        return sb.toString();
    }

    /** The full user message: a short framing sentence plus the statistics block. */
    public String buildInput(MarketAnalyzer.Result r) {
        return "Explain these statistics. All values come from daily closing prices and volumes in the "
             + "application's local historical data.\n\n" + formatStatistics(r);
    }
}
