import com.openai.client.OpenAIClient;
import com.openai.client.okhttp.OpenAIOkHttpClient;
import com.openai.models.responses.Response;
import com.openai.models.responses.ResponseCreateParams;

/**
 * {@link AiClient} backed by the official OpenAI Java library (Responses API).
 * This is the ONLY class that imports com.openai.*.
 *
 * <p>Configuration (environment variables, so no secret is ever stored in the source code):
 * <ul>
 *   <li>{@code OPENAI_API_KEY} - required</li>
 *   <li>{@code OPENAI_MODEL} - optional, defaults to {@link #DEFAULT_MODEL}</li>
 * </ul></p>
 */
public class OpenAiClient implements AiClient {
    public static final String DEFAULT_MODEL = "gpt-6.1-terra";

    private final String model;
    private OpenAIClient client;   // created on first use so the app starts even without a key

    public OpenAiClient() {
        String m = System.getenv("OPENAI_MODEL");
        this.model = (m == null || m.isBlank()) ? DEFAULT_MODEL : m.trim();
    }

    public static boolean isConfigured() {
        String key = System.getenv("OPENAI_API_KEY");
        return key != null && !key.isBlank();
    }

    public String getModel() { return model; }

    @Override
    public String complete(String instructions, String input) throws AiException {
        if (!isConfigured()) {
            throw new AiException("OPENAI_API_KEY is not set. Set it as an environment variable and restart the program.");
        }
        try {
            if (client == null) {
                client = OpenAIOkHttpClient.builder().fromEnv().maxRetries(2).build();
            }
            ResponseCreateParams params = ResponseCreateParams.builder()
                    .model(model)
                    .instructions(instructions)
                    .input(input)
                    .build();
            Response response = client.responses().create(params);

            StringBuilder text = new StringBuilder();
            response.output().stream()
                    .flatMap(item -> item.message().stream())
                    .flatMap(message -> message.content().stream())
                    .flatMap(content -> content.outputText().stream())
                    .forEach(outputText -> text.append(outputText.text()));

            if (text.toString().isBlank()) {
                throw new AiException("The AI model returned an empty response.");
            }
            return text.toString().trim();
        } catch (AiException e) {
            throw e;
        } catch (RuntimeException e) {
            // The library reports network, authentication, rate-limit and model errors as unchecked exceptions.
            throw new AiException("The OpenAI request failed: " + e.getMessage(), e);
        }
    }
}
