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
 * Safety filter thresholds. The integer values are those of the API's own
 * {@code HarmBlockThreshold} enum (v1beta safety.proto):
 * UNSPECIFIED = 0, BLOCK_LOW_AND_ABOVE = 1, BLOCK_MEDIUM_AND_ABOVE = 2,
 * BLOCK_ONLY_HIGH = 3, BLOCK_NONE = 4, OFF = 5.
 * (Before 1.2 the values of LOW_AND_ABOVE, HIGH_AND_ABOVE and ONLY_HIGH were wrong.)
 *
 * @author User
 */
public enum SafetyThreshold {
    @JsonProperty("BLOCK_LOW_AND_ABOVE")
    BLOCK_LOW_AND_ABOVE(1),
    @JsonProperty("BLOCK_MEDIUM_AND_ABOVE")
    BLOCK_MEDIUM_AND_ABOVE(2),
    @JsonProperty("BLOCK_ONLY_HIGH")
    BLOCK_ONLY_HIGH(3),
    @JsonProperty("BLOCK_NONE")
    BLOCK_NONE(4),
    @JsonProperty("OFF")
    OFF(5),
    /** The API has no such level; this is an alias of {@link #BLOCK_ONLY_HIGH} (3). */
    @Deprecated
    @JsonProperty("BLOCK_ONLY_HIGH")
    BLOCK_HIGH_AND_ABOVE(3);
    public final int value;

    private SafetyThreshold(int value) {
        this.value = value;
    }

}
