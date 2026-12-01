package littlejlib.geminiai.api1;

import com.fasterxml.jackson.annotation.*;
import lombok.*;
import lombok.experimental.Accessors;

@Data
@NoArgsConstructor
@Accessors(chain = true, fluent = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
@com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
public class CitationSource {

    @JsonProperty("startIndex")
    Integer startIndex;

    @JsonProperty("endIndex")
    Integer endIndex;

    @JsonProperty("uri")
    String uri;

    @JsonProperty("license")
    String license;
}