package littlejlib.geminiai.auth;

import java.net.http.HttpRequest;

/**
 * Authentication provider that uses API key as query parameter.
 * This is the traditional authentication method for Gemini API.
 */
public class ApiKeyAuthProvider implements AuthenticationProvider {

    private final String apiKey;

    public ApiKeyAuthProvider(String apiKey) {
        if (apiKey == null || apiKey.trim().isEmpty()) {
            throw new IllegalArgumentException("API key cannot be null or empty");
        }
        this.apiKey = apiKey;
    }

    @Override
    public String buildAuthenticatedEndpoint(String baseEndpoint) {
        // Add API key as query parameter
        String separator = baseEndpoint.contains("?") ? "&" : "?";
        return baseEndpoint + separator + "key=" + apiKey;
    }

    @Override
    public void applyAuthHeaders(HttpRequest.Builder requestBuilder) {
        // API key authentication doesn't require headers
        // Authentication is done via query parameter
    }
}
