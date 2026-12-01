package littlejlib.geminiai.api1;

import com.fasterxml.jackson.annotation.*;
import lombok.*;
import lombok.experimental.Accessors;

@Data
@NoArgsConstructor
@Accessors(chain = true, fluent = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
@com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
public class SafetySetting {

    @JsonProperty("category")
    String category;

    @JsonProperty("threshold")
    Integer threshold; // Using Integer as threshold value might be represented by SafetyThreshold enum later
}