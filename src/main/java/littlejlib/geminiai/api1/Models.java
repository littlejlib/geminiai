package littlejlib.geminiai.api1;

import java.util.*;
import com.fasterxml.jackson.annotation.*;
import lombok.*;
import lombok.experimental.Accessors;

@Data
@NoArgsConstructor
@Accessors(chain = true, fluent = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
@com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
public class Models {
    @JsonProperty("models")
    List<Model> models = new ArrayList<>();
    
    @JsonProperty("nextPageToken")  // Add this field to handle pagination
    String nextPageToken;
}