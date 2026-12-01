package littlejlib.geminiai.interactions;

import java.time.Duration;
import com.fasterxml.jackson.annotation.*;
import lombok.*;
import lombok.experimental.Accessors;

@Data
@NoArgsConstructor
@Accessors(chain = true, fluent = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true)
/** One element of an interaction's {@code input}: text, or a media file referenced by its File API URI. */
public class InputBlock {

    @JsonProperty("type")
    String type;

    @JsonProperty("text")
    String text;

    @JsonProperty("uri")
    String uri;

    @JsonProperty("mime_type")
    String mimeType;

    @JsonProperty("processing")
    MediaProcessing processing;

    public static InputBlock ofText(String text) { return new InputBlock().type("text").text(text); }

    public static InputBlock ofAudio(String uri, String mimeType) { return new InputBlock().type("audio").uri(uri).mimeType(mimeType); }

    public static InputBlock ofVideo(String uri, String mimeType) { return new InputBlock().type("video").uri(uri).mimeType(mimeType); }

    /** Only this interval of the media is processed and billed; timestamps the model writes stay positions in the whole file. */
    public InputBlock clip(Duration from, Duration to) {
        processing = new MediaProcessing().startOffset(from == null ? null : seconds(from)).endOffset(to == null ? null : seconds(to));
        return this;
    }

    static String seconds(Duration d) {
        var ms = d.toMillis();
        return (ms % 1000 == 0 ? String.valueOf(ms / 1000) : String.valueOf(ms / 1000.0)) + "s";
    }
}
