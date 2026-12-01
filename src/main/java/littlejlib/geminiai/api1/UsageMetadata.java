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
public class UsageMetadata {

    @JsonProperty("promptTokenCount")
    Integer promptTokenCount;

    @JsonProperty("candidatesTokenCount")
    Integer candidatesTokenCount;

    @JsonProperty("totalTokenCount")
    Integer totalTokenCount;

    @JsonProperty("promptTokensDetails")
    List<PromptTokensDetail> promptTokensDetails = new ArrayList<>(); // Initialize directly

    @JsonProperty("thoughtsTokenCount")
    Integer thoughtsTokenCount;
}