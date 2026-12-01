package littlejlib.geminiai.interactions;

import com.fasterxml.jackson.annotation.*;
import lombok.*;
import lombok.experimental.Accessors;

@Data
@NoArgsConstructor
@Accessors(chain = true, fluent = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true)
public class ModalityTokens {

    @JsonProperty("modality")
    String modality;

    @JsonProperty("tokens")
    Integer tokens;
}
