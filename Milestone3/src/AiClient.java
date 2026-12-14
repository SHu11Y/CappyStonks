/**
 *  OpenAiClient implements with the OpenAI Java library;
 */
public interface AiClient {
    String complete(String instructions, String input) throws AiException;
}
