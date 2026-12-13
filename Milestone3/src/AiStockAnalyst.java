/**
 * Milestone 3 - Option 1: AI Stock Analyst.
 *
 * <p>The Java application calculates the statistics ({@link MarketAnalyzer}); this class only asks the
 * AI model to INTERPRET them. The AI never replaces a calculation.</p>
 */
public class AiStockAnalyst {
    private final AiClient client;
    private final AnalysisPromptBuilder promptBuilder = new AnalysisPromptBuilder();

    public AiStockAnalyst(AiClient client) {
        this.client = client;
    }

    /** Returns the AI's plain-text interpretation of the given statistics. */
    public String analyze(MarketAnalyzer.Result result) throws AiException {
        if (result == null) throw new AiException("There are no statistics to analyze.");
        return client.complete(AnalysisPromptBuilder.INSTRUCTIONS, promptBuilder.buildInput(result));
    }
}
