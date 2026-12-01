package littlejlib.geminiai.api1.upload;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

@Data
@NoArgsConstructor
@Accessors(chain = true, fluent = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
@com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
public class UploadStartRequest {
    @JsonProperty("file")
    FileInfo file;

    @Data
    @NoArgsConstructor
    @Accessors(chain = true, fluent = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class FileInfo {
        @JsonProperty("display_name")
        String displayName;
    }
}