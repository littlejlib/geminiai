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
/** Body of {@code POST v1beta/interactions}. */
public class InteractionRequest {

    @JsonProperty("model")
    String model;

    @JsonProperty("input")
    List<InputBlock> input = new ArrayList<>();

    public static InteractionRequest of(String model, InputBlock... blocks) {
        return new InteractionRequest().model(model).input(new ArrayList<>(List.of(blocks)));
    }
}
