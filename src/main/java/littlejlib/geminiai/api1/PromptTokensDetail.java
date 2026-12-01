package littlejlib.geminiai.api1;

import com.fasterxml.jackson.annotation.*;
import lombok.*;
import lombok.experimental.Accessors;

@Data
@NoArgsConstructor
@Accessors(chain = true, fluent = true)
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PromptTokensDetail {

    @JsonProperty("modality")
    String modality;

    @JsonProperty("tokenCount")
    Integer tokenCount;
}