package littlejlib.geminiai.response;

import lombok.Value;
import lombok.experimental.Accessors;
import littlejlib.geminiai.api1.Response;

/**
 * Represents a response from the API that did not contain usable content
 * (e.g., blocked by safety filters, or no candidates generated).
 */
@Value 
@Accessors(chain = true, fluent = true)
public final class EmptyResponse implements GeminiGenericResponse {

    final Response response; // The full API response object (may contain reasons/ratings)
}