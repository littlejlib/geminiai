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
public class InteractionUsage {

    @JsonProperty("total_tokens")
    Integer totalTokens;

    @JsonProperty("total_input_tokens")
    Integer totalInputTokens;

    @JsonProperty("total_output_tokens")
    Integer totalOutputTokens;

    @JsonProperty("total_thought_tokens")
    Integer totalThoughtTokens;

    @JsonProperty("total_cached_tokens")
    Integer totalCachedTokens;

    @JsonProperty("input_tokens_by_modality")
    List<ModalityTokens> inputTokensByModality = new ArrayList<>();

    /** Input tokens of one modality ("audio", "text", "video", "image"), 0 when absent. */
    public int inputTokens(String modality) {
        return inputTokensByModality.stream().filter(m -> modality.equalsIgnoreCase(m.modality()))
                .mapToInt(m -> m.tokens() == null ? 0 : m.tokens()).sum();
    }
}
