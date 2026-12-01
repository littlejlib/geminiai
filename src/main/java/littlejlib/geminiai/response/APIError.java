package littlejlib.geminiai.response;

import lombok.Value; 
import lombok.experimental.Accessors;
import littlejlib.geminiai.api1.Error;
import littlejlib.geminiai.api1.Response;

/**
 * Represents a structured error returned by the Gemini API.
 */
@Value 
@Accessors(chain = true, fluent = true)
public final class APIError implements GeminiGenericResponse {
    final Error error; // The structured error details
    final Response response; // The full API response object containing the error

}