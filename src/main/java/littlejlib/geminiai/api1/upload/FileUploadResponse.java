package littlejlib.geminiai.api1.upload;

import com.fasterxml.jackson.annotation.*;
import lombok.*;
import lombok.experimental.Accessors;

@Data
@NoArgsConstructor
@Accessors(chain = true, fluent = true)
//@JsonIgnoreProperties(ignoreUnknown = true) // Be robust to extra fields
@JsonInclude(JsonInclude.Include.NON_NULL)
public class FileUploadResponse {
    @JsonProperty("file")
    UploadedFile file;

}