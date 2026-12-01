package littlejlib.geminiai.interactions;

import java.util.ArrayList;
import java.util.List;
import com.fasterxml.jackson.annotation.*;
import lombok.*;
import lombok.experimental.Accessors;

@Data
@NoArgsConstructor
@Accessors(chain = true, fluent = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true)
/** One step of an interaction's output: a {@code thought}, a {@code model_output}, a tool call, ... */
public class Step {

    @JsonProperty("type")
    String type;

    @JsonProperty("content")
    List<StepContent> content = new ArrayList<>();
}
