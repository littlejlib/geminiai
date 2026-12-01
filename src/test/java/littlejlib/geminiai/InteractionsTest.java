package littlejlib.geminiai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import littlejlib.geminiai.interactions.InputBlock;
import littlejlib.geminiai.interactions.InteractionRequest;
import littlejlib.geminiai.interactions.InteractionResponse;
import littlejlib.geminiai.service.GeminiApiService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class InteractionsTest {

    /** Same shape as a real v1beta/interactions answer for a clipped audio input (texts made up). */
    static final String RESPONSE = resource("/interaction-response.json");

    static String resource(String name) {
        try (var in = InteractionsTest.class.getResourceAsStream(name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    HttpServer server;

    @AfterEach
    void stop() {
        if (server != null) server.stop(0);
    }

    @Test
    void clippedAudioRequestHasTheDocumentedShape() throws Exception {
        var req = InteractionRequest.of("some-model",
                InputBlock.ofAudio("https://example.org/files/abc", "audio/ogg").clip(Duration.ofSeconds(1500), Duration.ofMillis(1590_500)),
                InputBlock.ofText("Transcribe"));
        var json = new ObjectMapper().readTree(new ObjectMapper().writeValueAsString(req));

        assertEquals("some-model", json.path("model").asText());
        var audio = json.path("input").path(0);
        assertEquals("audio", audio.path("type").asText());
        assertEquals("audio/ogg", audio.path("mime_type").asText());
        assertEquals("static", audio.path("processing").path("type").asText());
        assertEquals("1500s", audio.path("processing").path("start_offset").asText());
        assertEquals("1590.5s", audio.path("processing").path("end_offset").asText());
        var text = json.path("input").path(1);
        assertEquals("text", text.path("type").asText());
        assertFalse(text.has("uri"), "null fields are left out");
        assertFalse(text.has("processing"));
    }

    @Test
    void responseTextAndUsageAreRead() throws Exception {
        var r = new ObjectMapper().readValue(RESPONSE, InteractionResponse.class);
        assertEquals("[25:00] first line\n[26:29] last line", r.text(), "only model_output text, thoughts left out");
        assertEquals(2251, r.usage().inputTokens("audio"));
        assertEquals(0, r.usage().inputTokens("video"));
        assertEquals("completed", r.status());
    }

    @Test
    void createInteractionPostsWithHeaderKeyAndMapsErrors() throws Exception {
        var seenKey = new AtomicReference<String>();
        var seenBody = new AtomicReference<String>();
        var seenQuery = new AtomicReference<String>();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", ex -> {
            seenKey.set(ex.getRequestHeaders().getFirst("x-goog-api-key"));
            seenQuery.set(ex.getRequestURI().getRawQuery());
            var body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            seenBody.set(body);
            var bad = body.contains("\"bad-model\"");
            var out = (bad ? "{\"error\":{\"code\":404,\"message\":\"Model 'bad-model' not found.\"}}" : RESPONSE)
                    .getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(bad ? 404 : 200, out.length);
            ex.getResponseBody().write(out);
            ex.close();
        });
        server.start();
        var api = new GeminiApiService(HttpClient.newHttpClient(), new ObjectMapper())
                .apiBaseUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/");

        var r = api.createInteraction(InteractionRequest.of("some-model",
                InputBlock.ofAudio("u", "audio/ogg").clip(Duration.ofSeconds(60), Duration.ofSeconds(150)), InputBlock.ofText("t")), "test-key");
        assertEquals("[25:00] first line\n[26:29] last line", r.text());
        assertEquals("test-key", seenKey.get());
        assertNull(seenQuery.get(), "the key travels in the header, not the URL");
        assertTrue(seenBody.get().contains("\"start_offset\":\"60s\""), seenBody.get());

        var e = assertThrows(GeminiClientException.class,
                () -> api.createInteraction(InteractionRequest.of("bad-model", InputBlock.ofText("t")), "test-key"));
        assertTrue(e.getMessage().contains("HTTP 404") && e.getMessage().contains("not found"), e.getMessage());
    }
}
