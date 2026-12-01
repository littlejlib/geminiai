package littlejlib.geminiai.interactions;

import com.fasterxml.jackson.annotation.*;
import lombok.*;
import lombok.experimental.Accessors;

@Data
@NoArgsConstructor
@Accessors(chain = true, fluent = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true)
/** Server-side processing of an audio or video input; {@code static} mode allows clipping to an interval. */
public class MediaProcessing {

    @JsonProperty("type")
    String type = "static";

    /** Start of the clip as seconds ending in "s", e.g. "1500s" or "12.5s". */
    @JsonProperty("start_offset")
    String startOffset;

    /** End of the clip; past the media's end it clamps to the end. */
    @JsonProperty("end_offset")
    String endOffset;
}
