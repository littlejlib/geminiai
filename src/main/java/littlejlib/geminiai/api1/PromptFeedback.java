package littlejlib.geminiai.api1;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.util.ArrayList;
import java.util.List;

/**
 * Represents feedback for the prompt in a GenerateContent request.
 * This is part of the Gemini API response structure.
 */
@Data
@NoArgsConstructor
@Accessors(chain = true, fluent = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
@com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
public class PromptFeedback {

    /**
     * If set, indicates why the prompt was blocked.
     * Values might include: SAFETY, OTHER, BLOCKLIST, etc.
     */
    @JsonProperty("blockReason")
    String blockReason;

    /**
     * Safety ratings for the prompt input.
     */
    @JsonProperty("safetyRatings")
    List<SafetyRating> safetyRatings = new ArrayList<>();
}