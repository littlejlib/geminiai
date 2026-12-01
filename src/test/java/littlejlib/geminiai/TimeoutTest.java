package littlejlib.geminiai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import littlejlib.geminiai.api1.Content;
import littlejlib.geminiai.api1.Part;
import littlejlib.geminiai.api1.Request;
import littlejlib.geminiai.api1.Response;
import littlejlib.geminiai.service.GeminiApiService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

/** Stalled connections must fail within the configured limits, against a real local HTTP server. */
class TimeoutTest {

    static final String CHUNK = "data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"hi\"}]}}]}\n\n";

    HttpServer server;

    GeminiApiService serve(Consumer<HttpExchange> handler) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newCachedThreadPool());
        server.createContext("/", ex -> handler.accept(ex));
        server.start();
        return new GeminiApiService(HttpClient.newHttpClient(), new ObjectMapper())
                .modelsBaseUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/");
    }

    @AfterEach
    void stop() {
        if (server != null) server.stop(0);
    }

    static Request request() {
        return new Request().contents(List.of(new Content().role("user").parts(List.of(new Part().text("x")))));
    }

    static void write(HttpExchange ex, String s) {
        try {
            ex.getResponseBody().write(s.getBytes(StandardCharsets.UTF_8));
            ex.getResponseBody().flush();
        } catch (IOException ignored) {
            // client went away
        }
    }

    static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    static boolean causedByTimeout(Throwable e) {
        for (var t = e; t != null; t = t.getCause()) if (t instanceof HttpTimeoutException) return true;
        return false;
    }

    @Test
    void stalledStreamFailsAfterIdleTimeoutAndKeepsEarlierChunks() throws Exception {
        var api = serve(ex -> {
            try {
                ex.sendResponseHeaders(200, 0);
            } catch (IOException e) {
                return;
            }
            write(ex, CHUNK);
            sleep(30_000); // stall
        }).streamIdleTimeout(Duration.ofSeconds(1));

        var got = new ArrayList<Response>();
        var start = System.nanoTime();
        var e = assertThrows(GeminiClientException.class,
                () -> api.streamGenerateContentWithCallback("m", request(), "k", got::add));
        var secs = (System.nanoTime() - start) / 1e9;

        assertEquals(1, got.size(), "the chunk before the stall reaches the callback");
        assertTrue(causedByTimeout(e), "cause is an HttpTimeoutException: " + e);
        assertTrue(secs < 10, "failed after " + secs + " s, not after the 30 s stall");
    }

    @Test
    void responseThatNeverComesFailsAfterRequestTimeout() throws Exception {
        var api = serve(ex -> sleep(30_000)).requestTimeout(Duration.ofSeconds(1));

        var start = System.nanoTime();
        var e = assertThrows(GeminiClientException.class, () -> api.generateContent("m", request(), "k"));
        var secs = (System.nanoTime() - start) / 1e9;

        assertTrue(causedByTimeout(e), "cause is an HttpTimeoutException: " + e);
        assertTrue(secs < 10, "failed after " + secs + " s");
    }

    @Test
    void slowButSteadyStreamIsNotCutOff() throws Exception {
        var api = serve(ex -> {
            try {
                ex.sendResponseHeaders(200, 0);
            } catch (IOException e) {
                return;
            }
            for (var i = 0; i < 4; i++) {
                write(ex, CHUNK);
                sleep(400);
            }
            ex.close();
        }).streamIdleTimeout(Duration.ofSeconds(1));

        var got = new ArrayList<Response>();
        api.streamGenerateContentWithCallback("m", request(), "k", got::add);
        assertEquals(4, got.size());
        assertEquals("hi", got.get(3).candidates().get(0).content().parts().get(0).text());
    }
}
