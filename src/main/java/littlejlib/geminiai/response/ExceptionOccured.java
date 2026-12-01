package littlejlib.geminiai.response;

import lombok.Value;
import lombok.experimental.Accessors;

/**
 * Represents an exception that occurred during the client-side processing
 * or HTTP communication, preventing a standard API response.
 */
@Value 
@Accessors(chain = true, fluent = true)
public final class ExceptionOccured implements GeminiGenericResponse {
    final Throwable exception; // The caught exception
}