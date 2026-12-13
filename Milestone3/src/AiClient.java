/**
 * The only thing the rest of the application knows about an AI provider: send instructions plus
 * input text, get text back. {@link OpenAiClient} implements it with the OpenAI Java library;
 * tests can supply a fake implementation, so nothing else depends on the library.
 */
public interface AiClient {
    String complete(String instructions, String input) throws AiException;
}
