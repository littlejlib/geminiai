package littlejlib.geminiai.auth;

import java.net.http.HttpRequest;

/**
 * Interface for providing authentication to Gemini API requests.
 * Implementations can provide different authentication mechanisms like API keys or OAuth tokens.
 */
public interface AuthenticationProvider {

    /**
     * Builds the complete endpoint URL with any query parameters needed for authentication.
     *
     * @param baseEndpoint The base endpoint URL without authentication parameters
     * @return The complete endpoint URL with authentication query parameters if needed
     */
    String buildAuthenticatedEndpoint(String baseEndpoint);

    /**
     * Applies authentication headers to the HTTP request builder.
     *
     * @param requestBuilder The HTTP request builder to add authentication headers to
     */
    void applyAuthHeaders(HttpRequest.Builder requestBuilder);
}
