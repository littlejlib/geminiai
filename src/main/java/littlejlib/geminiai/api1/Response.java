package littlejlib.geminiai.api1;

import java.util.ArrayList;
import java.util.List;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.*; 
import lombok.experimental.Accessors;

@Data 
@NoArgsConstructor 
@Accessors(chain = true, fluent = true)
@JsonIgnoreProperties(ignoreUnknown = true) 
@JsonInclude(JsonInclude.Include.NON_NULL) 
public class Response {

    @JsonProperty("candidates")
    List<Candidate> candidates = new ArrayList<>(); 

    @JsonProperty("usageMetadata")
    UsageMetadata usageMetadata; 

    // This field represents an error *within* a potentially 2xx response (e.g., input validation)
    // It's distinct from an HTTP-level error.
    @JsonProperty("error")
    Error error; 
    
        
    /**
     * Feedback related to the prompt itself, especially for safety issues.
     */
    @JsonProperty("promptFeedback")
    PromptFeedback promptFeedback;
}