package littlejlib.geminiai.api1;

import java.util.*;
import com.fasterxml.jackson.annotation.*;
import lombok.*;
import lombok.experimental.Accessors;

@Data
@NoArgsConstructor
@Accessors(chain = true, fluent = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
@com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
public class Detail {

    @JsonProperty("@type") // Keep annotation for JSON field name
    String type; 
    
    @JsonProperty("reason")
    String reason;
    
    @JsonProperty("domain")
    String domain;
    
    @JsonProperty("metadata")
    DetailMetadata metadata;

    @JsonProperty("fieldViolations")
    List<FieldViolation> fieldViolations = new ArrayList<>(); // Initialize directly
}