# geminiai

A small Java client for the Gemini API (Google AI Studio API keys). It covers what most applications need: text and streaming generation, File API upload and status, model listing, generation config and safety settings, with Jackson as its only notable dependency.

## Maven

```xml
<dependency>
    <groupId>io.github.littlejlib</groupId>
    <artifactId>littlejlib-geminiai</artifactId>
    <version>1.3</version>
</dependency>
```

## Example

```java
var api = new GeminiApiService(HttpClient.newHttpClient(), new ObjectMapper());
var request = new Request().contents(List.of(
        new Content().role("user").parts(List.of(new Part().text("Say hello")))));
var response = api.generateContent("gemini-2.5-flash", request, apiKey);
```

Streaming: `api.streamGenerateContentWithCallback(model, request, apiKey, chunk -> ...)`. Files: `api.uploadFile(path, displayName, apiKey)`, then reference the returned URI in a `FileData` part.

## Notes

- `SafetyThreshold` values match the API's `HarmBlockThreshold` enum (`BLOCK_LOW_AND_ABOVE` 1 ... `OFF` 5). Before 1.2 three of them were wrong.
- All response classes ignore unknown JSON fields, so new fields added by the API do not break parsing.
- Every call is time-limited (since 1.4): `requestTimeout` (default 10 min, the whole exchange for non-streaming calls), `uploadTimeout` (30 min), and `streamIdleTimeout` (5 min without data closes a stream with an `HttpTimeoutException`; chunks received before that have already reached your callback). Set any of them on `GeminiApiService`, or `null` for no limit. Give your `HttpClient` a `connectTimeout` too.
- The API's rate limits apply per Google Cloud project, not per key.

## License

Apache License 2.0.
