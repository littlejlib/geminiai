package littlejlib.geminiai.api1;

import java.util.*;
import com.fasterxml.jackson.annotation.*;
import lombok.*;
import lombok.experimental.Accessors;

@Data
@NoArgsConstructor 
@Accessors(chain = true, fluent = true) 
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class Candidate {

    @JsonProperty("content")
    Content content;

    @JsonProperty("finishReason")
    String finishReason;

    @JsonProperty("index")
    Integer index;

    @JsonProperty("safetyRatings")
    List<SafetyRating> safetyRatings = new ArrayList<>(); // Initialize directly

    @JsonProperty("citationMetadata")
    CitationMetadata citationMetadata;
}