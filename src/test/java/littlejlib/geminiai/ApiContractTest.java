package littlejlib.geminiai;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import littlejlib.geminiai.api1.Models;
import littlejlib.geminiai.api1.SafetySetting;

import static org.junit.jupiter.api.Assertions.*;

class ApiContractTest {

    /** Values of the API's HarmBlockThreshold enum (v1beta safety.proto). */
    @Test
    void thresholdValuesMatchTheApiProto() {
        assertEquals(1, SafetyThreshold.BLOCK_LOW_AND_ABOVE.value);
        assertEquals(2, SafetyThreshold.BLOCK_MEDIUM_AND_ABOVE.value);
        assertEquals(3, SafetyThreshold.BLOCK_ONLY_HIGH.value);
        assertEquals(4, SafetyThreshold.BLOCK_NONE.value);
        assertEquals(5, SafetyThreshold.OFF.value);
    }

    @SuppressWarnings("deprecation")
    @Test
    void deprecatedAliasMeansOnlyHigh() {
        assertEquals(SafetyThreshold.BLOCK_ONLY_HIGH.value, SafetyThreshold.BLOCK_HIGH_AND_ABOVE.value);
    }

    @Test
    void serialisedSafetySettingCarriesTheProtoValue() throws Exception {
        var mapper = new ObjectMapper();
        for (var t : SafetyThreshold.values()) {
            var json = mapper.writeValueAsString(
                    new SafetySetting().category("HARM_CATEGORY_HARASSMENT").threshold(t.value));
            assertTrue(json.contains("\"threshold\":" + t.value), json);
        }
    }

    /** A plain default mapper (no configuration) must also tolerate fields Google adds later. */
    @Test
    void listModelsResponseWithUnknownFieldsParses() throws Exception {
        String body = """
            {"models":[{"name":"models/x","version":"1","displayName":"X",
              "inputTokenLimit":1000,"outputTokenLimit":100,
              "supportedGenerationMethods":["generateContent"],
              "someFutureField":{"a":1},"thinking":true}],
             "nextPageToken":"t","anotherNewField":[1,2]}
            """;
        Models m = new ObjectMapper().readValue(body, Models.class);
        assertEquals(1, m.models().size());
        assertEquals("models/x", m.models().get(0).name());
        assertEquals("t", m.nextPageToken());
    }
}
