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
public class Model {

    @JsonProperty("name")
    String name;

    @JsonProperty("version")
    String version;

    @JsonProperty("displayName")
    String displayName;

    @JsonProperty("description")
    String description;

    @JsonProperty("inputTokenLimit")
    Integer inputTokenLimit;

    @JsonProperty("outputTokenLimit")
    Integer outputTokenLimit;

    @JsonProperty("supportedGenerationMethods")
    List<String> supportedGenerationMethods = new ArrayList<>();

    @JsonProperty("temperature")
    Double temperature;

    @JsonProperty("topP")
    Integer topP;

    @JsonProperty("topK")
    Integer topK;

    @JsonProperty("maxTemperature")
    Integer maxTemperature;
}