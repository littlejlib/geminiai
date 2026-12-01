package littlejlib.geminiai;

import java.net.http.HttpResponse;

/**
 * Custom exception for GeminiClient operations.
 * @author User (and AI Refactoring)
 */
public class GeminiClientException extends Exception {

    private final HttpResponse<?> httpResponse; // Store the response if available

    // Constructor when there's an underlying cause (e.g., IOException, InterruptedException)
    public GeminiClientException(String message, Throwable cause) {
        super(message, cause);
        this.httpResponse = null;
    }

     // Constructor for errors originating from the HTTP response itself
    public GeminiClientException(String message, Throwable cause, HttpResponse<?> response) {
        super(message, cause);
        this.httpResponse = response;
    }

    // Constructor for errors without a specific underlying exception but with a response
     public GeminiClientException(String message, HttpResponse<?> response) {
        super(message);
        this.httpResponse = response;
    }

     // Constructor for errors like payload serialization where there's no response yet
     public GeminiClientException(String message) {
        super(message);
        this.httpResponse = null;
    }


    /**
     * Gets the HttpResponse associated with this exception, if available.
     * Might be null if the exception occurred before the request was sent or completed.
     * @return The HttpResponse, or null.
     */
    public HttpResponse<?> getHttpResponse() {
        return httpResponse;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder(super.toString());
        if (httpResponse != null) {
            sb.append("\nHTTP Status Code: ").append(httpResponse.statusCode());
            // Avoid printing the full body directly in toString(), it can be huge.
            // Provide access via getHttpResponse() if needed.
            // String body = httpResponse.body() instanceof String ? (String) httpResponse.body() : "[non-string body]";
            // sb.append("\nResponse Body Snippet: ").append(body.length() > 100 ? body.substring(0, 100) + "..." : body);
        }
        return sb.toString();
    }
}