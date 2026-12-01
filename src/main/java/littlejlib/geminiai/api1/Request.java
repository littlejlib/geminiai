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
public class Request {

    @JsonProperty("contents")
    List<Content> contents = new ArrayList<>();

    @JsonProperty("generationConfig")
    GenerationConfig generationConfig;

    @JsonProperty("safetySettings")
    List<SafetySetting> safetySettings = new ArrayList<>();
}