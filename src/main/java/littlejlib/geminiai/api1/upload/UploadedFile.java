package littlejlib.geminiai.api1.upload;

import com.fasterxml.jackson.annotation.*;
import lombok.*;
import lombok.experimental.Accessors;
import littlejlib.geminiai.api1.Status;


@Data
@NoArgsConstructor
@Accessors(chain = true, fluent = true)
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
//@JsonIgnoreProperties(ignoreUnknown = true) // Be robust to extra fields
public class UploadedFile {

    @JsonProperty("name")
    String name; // Format: "files/random-string"

    @JsonProperty("displayName")
    String displayName;

    @JsonProperty("mimeType")
    String mimeType;

    @JsonProperty("sizeBytes")
    String sizeBytes; // API returns as string

    @JsonProperty("createTime")
    String createTime;

    @JsonProperty("updateTime")
    String updateTime;

    @JsonProperty("expirationTime")
    String expirationTime;

    @JsonProperty("sha256Hash")
    String sha256Hash;

    @JsonProperty("uri")
    String uri; // The crucial field: "gs://generativelanguage.googleapis.com/..."

    @JsonProperty("state")
    String state; // e.g., "ACTIVE"
    
    @JsonProperty("error")
    Status error; // Add this field to hold error information
}
