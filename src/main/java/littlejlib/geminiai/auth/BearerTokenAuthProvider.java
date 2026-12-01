package littlejlib.geminiai.auth;

import java.net.http.HttpRequest;

/**
 * Authentication provider that uses OAuth Bearer token with Authorization header.
 * This authentication method is used when accessing Gemini API via OAuth.
 *
 * Supports both user GCP projects and Google's internal project (681255809395).
 */
public class BearerTokenAuthProvider implements AuthenticationProvider {

    private final String accessToken;
    private final String projectId;

    /**
     * Creates a Bearer token auth provider with access token only.
     * Uses Google's internal project for quota management.
     *
     * @param accessToken OAuth 2.0 access token
     */
    public BearerTokenAuthProvider(String accessToken) {
        this(accessToken, null);
    }

    /**
     * Creates a Bearer token auth provider with access token and project ID.
     *
     * @param accessToken OAuth 2.0 access token
     * @param projectId GCP project ID for billing/quota (can be null to use Google's internal project)
     */
    public BearerTokenAuthProvider(String accessToken, String projectId) {
        if (accessToken == null || accessToken.trim().isEmpty()) {
            throw new IllegalArgumentException("Access token cannot be null or empty");
        }
        this.accessToken = accessToken;
        this.projectId = projectId;
    }

    @Override
    public String buildAuthenticatedEndpoint(String baseEndpoint) {
        // Bearer token authentication doesn't add query parameters
        return baseEndpoint;
    }

    @Override
    public void applyAuthHeaders(HttpRequest.Builder requestBuilder) {
        // Add Authorization header with Bearer token
        requestBuilder.header("Authorization", "Bearer " + accessToken);

        // Add project ID header if provided
        if (projectId != null && !projectId.trim().isEmpty()) {
            requestBuilder.header("x-goog-user-project", projectId);
        }
    }
}
