package littlejlib.geminiai.response;

import lombok.Value; 
import lombok.experimental.Accessors;
import littlejlib.geminiai.api1.Response;

/**
 * Represents a successful AI response containing text.
 */
@Value 
@Accessors(chain = true, fluent = true)
public final class AIResponse implements GeminiGenericResponse {
    final Response response; // The full API response object
    final String responseText; // The extracted text content

}