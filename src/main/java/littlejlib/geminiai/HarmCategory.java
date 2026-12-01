package littlejlib.geminiai;

import com.fasterxml.jackson.annotation.JsonProperty;

/*
 * Copyright 2024 User.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

/**
 *
 * @author User
 */
public enum HarmCategory {
    @JsonProperty("HARM_CATEGORY_HARASSMENT")
    HARASSMENT(),
    @JsonProperty("HARM_CATEGORY_HATE_SPEECH")
    HATE_SPEECH,
    @JsonProperty("HARM_CATEGORY_SEXUALLY_EXPLICIT")
    SEXUALLY_EXPLICIT,
    @JsonProperty("HARM_CATEGORY_DANGEROUS_CONTENT")
    DANGEROUS_CONTENT;
    public final String fullName;

    private HarmCategory() {
        fullName = "HARM_CATEGORY_"+name();
    }
    
}