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
/** Answer of {@code POST v1beta/interactions}. */
public class InteractionResponse {

    @JsonProperty("id")
    String id;

    @JsonProperty("status")
    String status;

    @JsonProperty("model")
    String model;

    @JsonProperty("usage")
    InteractionUsage usage;

    @JsonProperty("steps")
    List<Step> steps = new ArrayList<>();

    /** The text of every {@code model_output} step, joined. */
    public String text() {
        var sb = new StringBuilder();
        for (var s : steps) if ("model_output".equals(s.type()) && s.content() != null)
            for (var c : s.content()) if (c.text() != null) sb.append(c.text());
        return sb.toString();
    }
}
