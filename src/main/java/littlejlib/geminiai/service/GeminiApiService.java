package littlejlib.geminiai.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import littlejlib.geminiai.GeminiClientException;
import littlejlib.geminiai.GenerationMethods;
// Assuming POJOs are here
import littlejlib.geminiai.api1.*;
import littlejlib.geminiai.api1.upload.FileUploadResponse;
import littlejlib.geminiai.api1.upload.UploadStartRequest;
import littlejlib.geminiai.api1.upload.UploadedFile; // Import UploadedFile
import littlejlib.geminiai.auth.ApiKeyAuthProvider;
import littlejlib.geminiai.auth.AuthenticationProvider;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList; // Import List if needed elsewhere
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public class GeminiApiService {

    private static final String API_BASE_ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/models/";
    private static final String FILE_UPLOAD_ENDPOINT = "https://generativelanguage.googleapis.com/upload/v1beta/files";

    private final HttpClient httpClient;
    private final ObjectMapper objMapper;

    private String modelsBase = API_BASE_ENDPOINT;
    private Duration requestTimeout = Duration.ofMinutes(10);
    private Duration uploadTimeout = Duration.ofMinutes(30);
    private Duration streamIdleTimeout = Duration.ofMinutes(5);

    public GeminiApiService(HttpClient httpClient, ObjectMapper objMapper) {
        this.httpClient = httpClient;
        this.objMapper = objMapper;
    }

    /** Whole-exchange limit for non-streaming calls, and the wait for a stream's response headers. {@code null} = no limit. Default 10 min. */
    public GeminiApiService requestTimeout(Duration t) { this.requestTimeout = t; return this; }

    /** Limit for sending a file's bytes to the File API. {@code null} = no limit. Default 30 min. */
    public GeminiApiService uploadTimeout(Duration t) { this.uploadTimeout = t; return this; }

    /** A stream that delivers no data for this long is closed and fails with a timeout. {@code null} = never. Default 5 min. */
    public GeminiApiService streamIdleTimeout(Duration t) { this.streamIdleTimeout = t; return this; }

    /** Base URL of the models endpoint, ending in "/" (default {@value #API_BASE_ENDPOINT}); for a proxy or a test server. */
    public GeminiApiService modelsBaseUrl(String url) { this.modelsBase = url; return this; }

    public Duration requestTimeout() { return requestTimeout; }
    public Duration uploadTimeout() { return uploadTimeout; }
    public Duration streamIdleTimeout() { return streamIdleTimeout; }

    /** Sends with an overall time limit; a timeout surfaces as {@link HttpTimeoutException} (an IOException). */
    private <T> HttpResponse<T> send(HttpRequest req, HttpResponse.BodyHandler<T> handler, Duration timeout)
            throws IOException, InterruptedException {
        if (timeout == null) return httpClient.send(req, handler);
        var future = httpClient.sendAsync(req, handler);
        try {
            return future.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            throw new HttpTimeoutException("No complete response within " + timeout.toSeconds() + " s (request timeout)");
        } catch (ExecutionException e) {
            if (e.getCause() instanceof IOException io) throw io;
            throw new IOException(e.getCause());
        }
    }

    // --- Interactions API (v1beta) ---

    private String apiBase = "https://generativelanguage.googleapis.com/v1beta/";

    /** Base URL for the Interactions API, ending in "/" (default the v1beta root); for a proxy or a test server. */
    public GeminiApiService apiBaseUrl(String url) { this.apiBase = url; return this; }

    /**
     * Runs one interaction ({@code POST v1beta/interactions}). Unlike generateContent, an audio or video input can be
     * clipped ({@link littlejlib.geminiai.interactions.InputBlock#clip}): only that interval is processed and billed,
     * so a failed transcription can resume from a timestamp on the same uploaded file.
     */
    public littlejlib.geminiai.interactions.InteractionResponse createInteraction(
            littlejlib.geminiai.interactions.InteractionRequest request, String apiKey) throws GeminiClientException {
        String json;
        try {
            json = objMapper.writeValueAsString(request);
        } catch (JsonProcessingException e) {
            throw new GeminiClientException("Failed to serialize interaction request", e);
        }
        var req = HttpRequest.newBuilder(URI.create(apiBase + "interactions"))
                .header("Content-Type", "application/json")
                .header("x-goog-api-key", apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
        try {
            var res = send(req, HttpResponse.BodyHandlers.ofString(), requestTimeout);
            if (res.statusCode() >= 200 && res.statusCode() < 300) {
                try {
                    return objMapper.readValue(res.body(), littlejlib.geminiai.interactions.InteractionResponse.class);
                } catch (JsonProcessingException e) {
                    throw new GeminiClientException("Failed to parse interaction response", e, res);
                }
            }
            var message = res.body();
            try {
                var node = objMapper.readTree(res.body()).path("error").path("message");
                if (!node.isMissingNode()) message = node.asText();
            } catch (JsonProcessingException ignored) {
                // keep the raw body
            }
            throw new GeminiClientException("Interaction failed with HTTP " + res.statusCode() + ": " + message, res);
        } catch (IOException | InterruptedException e) {
            throw new GeminiClientException("Interaction HTTP request failed", e);
        }
    }

    // --- Endpoint Builders (Legacy API Key) ---
    private String buildModelEndpoint(String modelId, GenerationMethods method, String apiKey) {
        String endpoint = modelsBase + modelId + ":" + method.name() + "?key=" + apiKey;
        if (method == GenerationMethods.streamGenerateContent) {
            endpoint += "&alt=sse";  // Add SSE parameter for streaming
        }
        return endpoint;
    }

    private String buildListModelsEndpoint(String apiKey) {
        return modelsBase + "?key=" + apiKey;
    }

    private String buildUploadStartEndpoint(String apiKey) {
        return FILE_UPLOAD_ENDPOINT + "?key=" + apiKey;
    }

    // --- Endpoint Builders (OAuth/AuthenticationProvider) ---
    private String buildModelEndpointWithAuth(String modelId, GenerationMethods method, AuthenticationProvider authProvider) {
        String baseEndpoint = modelsBase + modelId + ":" + method.name();
        if (method == GenerationMethods.streamGenerateContent) {
            baseEndpoint += "?alt=sse";  // Add SSE parameter for streaming
        }
        return authProvider.buildAuthenticatedEndpoint(baseEndpoint);
    }

    private String buildListModelsEndpointWithAuth(AuthenticationProvider authProvider) {
        return authProvider.buildAuthenticatedEndpoint(modelsBase);
    }

    private String buildUploadStartEndpointWithAuth(AuthenticationProvider authProvider) {
        return authProvider.buildAuthenticatedEndpoint(FILE_UPLOAD_ENDPOINT);
    }

    /**
     * Detects MIME type for a file, with fallback for common audio/video formats
     */
    private String detectMimeType(Path filePath) throws IOException {
        String mimeType = Files.probeContentType(filePath);

        // If system detection failed, use file extension-based detection
        if (mimeType == null) {
            String fileName = filePath.getFileName().toString().toLowerCase();

            // Audio formats
            if (fileName.endsWith(".mka")) {
                mimeType = "audio/x-matroska";
            } else if (fileName.endsWith(".mkv")) {
                mimeType = "video/x-matroska";
            } else if (fileName.endsWith(".webm") || fileName.endsWith(".weba")) {
                mimeType = "audio/webm";
            } else if (fileName.endsWith(".m4a")) {
                mimeType = "audio/mp4";
            } else if (fileName.endsWith(".mp3")) {
                mimeType = "audio/mpeg";
            } else if (fileName.endsWith(".wav")) {
                mimeType = "audio/wav";
            } else if (fileName.endsWith(".opus")) {
                mimeType = "audio/opus";
            } else if (fileName.endsWith(".ogg")) {
                mimeType = "audio/ogg";
            } else if (fileName.endsWith(".aac")) {
                mimeType = "audio/aac";
            } else if (fileName.endsWith(".flac")) {
                mimeType = "audio/flac";
            }
            // Video formats
            else if (fileName.endsWith(".mp4")) {
                mimeType = "video/mp4";
            } else if (fileName.endsWith(".avi")) {
                mimeType = "video/x-msvideo";
            } else if (fileName.endsWith(".mov")) {
                mimeType = "video/quicktime";
            }
            // Image formats
            else if (fileName.endsWith(".jpg") || fileName.endsWith(".jpeg")) {
                mimeType = "image/jpeg";
            } else if (fileName.endsWith(".png")) {
                mimeType = "image/png";
            } else if (fileName.endsWith(".gif")) {
                mimeType = "image/gif";
            } else if (fileName.endsWith(".webp")) {
                mimeType = "image/webp";
            }
            // Document formats
            else if (fileName.endsWith(".pdf")) {
                mimeType = "application/pdf";
            } else if (fileName.endsWith(".txt")) {
                mimeType = "text/plain";
            }
            // Default fallback
            else {
                mimeType = "application/octet-stream";
                System.err.println("Warning: Could not determine MIME type for " + filePath + ". Using default: " + mimeType);
            }
        }

        return mimeType;
    }

    public Models listModels(String apiKey) throws GeminiClientException {
        Models completeResults = new Models().models(new ArrayList<>());
        String pageToken = null;

        do {
            String endpoint = buildListModelsEndpoint(apiKey, pageToken);
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(endpoint))
                    .header("Content-Type", "application/json")
                    .GET()
                    .build();

            try {
                HttpResponse<String> res = send(req, HttpResponse.BodyHandlers.ofString(), requestTimeout);
                if (res.statusCode() >= 200 && res.statusCode() < 300) {
                    try {
                        Models pageResults = objMapper.readValue(res.body(), Models.class);

                        // Add models from this page to our complete results
                        if (pageResults.models() != null) {
                            completeResults.models().addAll(pageResults.models());
                        }

                        // Update page token for next iteration
                        pageToken = pageResults.nextPageToken();

                    } catch (JsonProcessingException e) {
                        throw new GeminiClientException("Failed to parse list models response", e, res);
                    }
                } else {
                    throw new GeminiClientException("List models API request failed", null, res);
                }
            } catch (IOException | InterruptedException e) {
                throw new GeminiClientException("List models HTTP request failed", e);
            }
        } while (pageToken != null && !pageToken.isEmpty());

        return completeResults;
    }

    // Modified endpoint builder to include the pageToken parameter
    private String buildListModelsEndpoint(String apiKey, String pageToken) {
        String endpoint = modelsBase + "?key=" + apiKey;
        if (pageToken != null && !pageToken.isEmpty()) {
            endpoint += "&pageToken=" + pageToken;
        }
        return endpoint;
    }

    // --- API Methods ---
    public Models listModels_old(String apiKey) throws GeminiClientException {
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(buildListModelsEndpoint(apiKey)))
                .header("Content-Type", "application/json")
                .GET().build();
        try {
            HttpResponse<String> res = send(req, HttpResponse.BodyHandlers.ofString(), requestTimeout);
            if (res.statusCode() >= 200 && res.statusCode() < 300) {
                try { // Added try-catch for parsing
                    return objMapper.readValue(res.body(), Models.class);
                } catch (JsonProcessingException e) {
                    throw new GeminiClientException("Failed to parse list models response", e, res);
                }
            } else {
                throw new GeminiClientException("List models API request failed", null, res);
            }
        } catch (IOException | InterruptedException e) {
            throw new GeminiClientException("List models HTTP request failed", e);
        }
    }

    public Response generateContent(String modelId, Request requestPayload, String apiKey) throws GeminiClientException {
        String jsonPayload;
        try {
            jsonPayload = objMapper.writeValueAsString(requestPayload);
        } catch (JsonProcessingException e) {
            throw new GeminiClientException("Failed to serialize request payload", e);
        }
        GenerationMethods apiMethod = GenerationMethods.generateContent;
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(buildModelEndpoint(modelId, apiMethod, apiKey)))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(jsonPayload)).build();
        try {
            HttpResponse<String> res = send(req, HttpResponse.BodyHandlers.ofString(), requestTimeout);
            return parseHttpResponse(res, Response.class);
        } catch (IOException | InterruptedException e) {
            throw new GeminiClientException("Generate content HTTP request failed", e);
        }
    }

    public UploadedFile uploadFile(Path localFilePath, String displayName, String apiKey) throws GeminiClientException, IOException {
        if (!Files.exists(localFilePath)) {
            throw new FileNotFoundException("Upload file not found: " + localFilePath);
        }
        long fileSize = Files.size(localFilePath);
        String mimeType = detectMimeType(localFilePath);
        String effectiveDisplayName = (displayName != null && !displayName.isBlank()) ? displayName : localFilePath.getFileName().toString();
        // Step 1: Start Resumable Upload
        String uploadUri = startUploadSession(fileSize, mimeType, effectiveDisplayName, apiKey);
        // Step 2: Upload Bytes and Finalize
        return uploadFileBytes(uploadUri, localFilePath, fileSize);
    }

    // --- Helper Methods for Upload ---
    private String startUploadSession(long fileSize, String mimeType, String effectiveDisplayName, String apiKey) throws GeminiClientException, IOException {
        String startUploadUrl = buildUploadStartEndpoint(apiKey);
        var startRequestInfo = new UploadStartRequest.FileInfo().displayName(effectiveDisplayName);
        var startRequestPayload = new UploadStartRequest().file(startRequestInfo);
        String startJsonPayload;
        try { // Added try-catch for serialization
            startJsonPayload = objMapper.writeValueAsString(startRequestPayload);
        } catch (JsonProcessingException e) {
            throw new GeminiClientException("Failed to serialize upload start request", e);
        }

        HttpRequest startReq = HttpRequest.newBuilder()
                .uri(URI.create(startUploadUrl))
                .POST(HttpRequest.BodyPublishers.ofString(startJsonPayload))
                .header("Content-Type", "application/json")
                .header("X-Goog-Upload-Protocol", "resumable")
                .header("X-Goog-Upload-Command", "start")
                .header("X-Goog-Upload-Header-Content-Length", String.valueOf(fileSize))
                .header("X-Goog-Upload-Header-Content-Type", mimeType).build();
        try {
            System.out.println("Starting file upload for: " + effectiveDisplayName + " (" + mimeType + ", " + fileSize + " bytes)");
            HttpResponse<String> startRes = send(startReq, HttpResponse.BodyHandlers.ofString(), requestTimeout);
            if (startRes.statusCode() != 200) {
                throw new GeminiClientException("Failed to start file upload", null, startRes);
            }
            Optional<String> uploadUriOpt = startRes.headers().firstValue("X-Goog-Upload-Url");
            if (uploadUriOpt.isEmpty()) {
                uploadUriOpt = startRes.headers().firstValue("x-goog-upload-url"); // Case-insensitive check
            }
            if (uploadUriOpt.isEmpty()) {
                throw new GeminiClientException("Could not find 'X-Goog-Upload-Url' header", null, startRes);
            }
            return uploadUriOpt.get().trim();
        } catch (IOException | InterruptedException e) {
            throw new GeminiClientException("HTTP request failed during upload start", e);
        }
    }

    private UploadedFile uploadFileBytes(String uploadUri, Path localFilePath, long fileSize) throws GeminiClientException, IOException {
        HttpRequest uploadReq = HttpRequest.newBuilder()
                .uri(URI.create(uploadUri))
                .POST(HttpRequest.BodyPublishers.ofFile(localFilePath))
                // .header("Content-Length", String.valueOf(fileSize)) // <<< REMOVED THIS LINE
                .header("X-Goog-Upload-Offset", "0")
                .header("X-Goog-Upload-Command", "upload, finalize")
                .build();
        try {
            System.out.println("Uploading file content...");
            HttpResponse<String> uploadRes = send(uploadReq, HttpResponse.BodyHandlers.ofString(), uploadTimeout);
            if (uploadRes.statusCode() != 200) {
                String errorDetails = tryParseErrorDetails(uploadRes.body());
                throw new GeminiClientException("File upload failed. " + errorDetails, null, uploadRes);
            }
            // Parse the successful response
            try { // Added try-catch for parsing
                FileUploadResponse finalResponse = objMapper.readValue(uploadRes.body(), FileUploadResponse.class);
                if (finalResponse == null || finalResponse.file() == null || finalResponse.file().uri() == null) {
                    throw new GeminiClientException("Upload successful but failed to parse file URI from response", null, uploadRes);
                }
                System.out.println("File upload successful!");
                return finalResponse.file();
            } catch (JsonProcessingException e) {
                throw new GeminiClientException("Upload successful but failed to parse response JSON", e, uploadRes);
            }
        } catch (IOException | InterruptedException e) {
            throw new GeminiClientException("HTTP request failed during file content upload", e);
        }
    }

    // --- Generic Response Parsing Helper ---
    private <T> T parseHttpResponse(HttpResponse<String> res, Class<T> valueType) throws GeminiClientException {
        if (res.statusCode() >= 200 && res.statusCode() < 300) {
            try {
                return objMapper.readValue(res.body(), valueType);
            } catch (JsonProcessingException e) {
                throw new GeminiClientException("Failed to parse successful response body: " + res.body(), e, res);
            }
        } else {
            // Attempt to parse structured error from non-2xx response
            try {
                Response errorResponse = objMapper.readValue(res.body(), Response.class);
                if (errorResponse.error() != null && valueType.equals(Response.class)) {
                    @SuppressWarnings("unchecked")
                    T castedResponse = (T) errorResponse;
                    return castedResponse;
                }
            } catch (JsonProcessingException ignored) {
                /* Body might not be a Response object */ }
            // If parsing fails or no structured error, throw generic exception
            throw new GeminiClientException("API request failed", null, res);
        }
    }

    // Helper to extract error message from potential JSON error body
    private String tryParseErrorDetails(String body) {
        try {
            Response errorResponse = objMapper.readValue(body, Response.class);
            if (errorResponse.error() != null && errorResponse.error().message() != null) {
                return String.format("API Error: %s (Code: %d)",
                        errorResponse.error().message(),
                        errorResponse.error().code() != null ? errorResponse.error().code() : -1); // Handle null code
            }
        } catch (Exception ignored) {
        } // Ignore if parsing fails
        return "Raw Body: " + (body != null && body.length() > 200 ? body.substring(0, 200) + "..." : body); // Avoid printing huge/null bodies
    }

    public UploadedFile getFileStatus(String fileName, String apiKey) throws GeminiClientException {
        String endpointUrl = "https://generativelanguage.googleapis.com/v1beta/" + fileName + "?key=" + apiKey;

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(endpointUrl))
                .GET()
                .build();

        try {
            HttpResponse<String> res = send(req, HttpResponse.BodyHandlers.ofString(), requestTimeout);

            if (res.statusCode() == 200) {
                try {
                    // Parse directly to UploadedFile, not FileUploadResponse
                    UploadedFile fileStatus = objMapper.readValue(res.body(), UploadedFile.class);
                    return fileStatus;
                } catch (JsonProcessingException e) {
                    throw new GeminiClientException("Failed to parse file status response", e, res);
                }
            } else {
                throw new GeminiClientException("Failed to get file status", null, res);
            }
        } catch (IOException | InterruptedException e) {
            throw new GeminiClientException("HTTP request for file status failed", e);
        }
    }

    // Add a new method to handle streaming content generation
    /**
     * Generates content using the streaming endpoint.
     *
     * @param modelId The Gemini model to use
     * @param requestPayload The request containing prompt and configuration
     * @param apiKey API key for authentication
     * @return A list of Response objects representing each chunk of the stream
     * @throws GeminiClientException If the API request fails
     */
    public List<Response> streamGenerateContent(String modelId, Request requestPayload, String apiKey) throws GeminiClientException {
        String jsonPayload;
        try {
            jsonPayload = objMapper.writeValueAsString(requestPayload);
        } catch (JsonProcessingException e) {
            throw new GeminiClientException("Failed to serialize request payload for streaming", e);
        }

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(buildModelEndpoint(modelId, GenerationMethods.streamGenerateContent, apiKey)))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(jsonPayload))
                .build();

        List<Response> responses = new ArrayList<>();
        try {
            HttpResponse<InputStream> httpResponse = send(req, HttpResponse.BodyHandlers.ofInputStream(), requestTimeout);

            if (httpResponse.statusCode() >= 200 && httpResponse.statusCode() < 300) {
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(IdleTimeoutInputStream.wrap(httpResponse.body(), streamIdleTimeout), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        if (line.startsWith("data: ")) {
                            String dataContent = line.substring("data: ".length()).trim();
                            if (!dataContent.isEmpty()) {
                                try {
                                    Response streamChunk = objMapper.readValue(dataContent, Response.class);
                                    responses.add(streamChunk);
                                } catch (JsonProcessingException e) {
                                    System.err.println("Warning: Failed to parse SSE data chunk: " + e.getMessage());
                                }
                            }
                        }
                    }
                }
            } else {
                // Handle non-2xx HTTP status for the stream request itself
                String errorBodyString;
                try (InputStream errorStream = httpResponse.body(); ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
                    byte[] buffer = new byte[1024];
                    int bytesRead;
                    while ((bytesRead = errorStream.read(buffer)) != -1) {
                        baos.write(buffer, 0, bytesRead);
                    }
                    errorBodyString = baos.toString(StandardCharsets.UTF_8);
                }

                // Try to parse error response
                try {
                    Response errorApiResponse = objMapper.readValue(errorBodyString, Response.class);
                    if (errorApiResponse.error() != null) {
                        throw new GeminiClientException(
                                "Stream generation API request failed with HTTP status " + httpResponse.statusCode()
                                + ". API Error: " + errorApiResponse.error().message(), (Throwable) null);
                    }
                } catch (JsonProcessingException e) {
                    throw new GeminiClientException(
                            "Stream generation API request failed with HTTP status " + httpResponse.statusCode()
                            + ". Body: " + errorBodyString, e);
                }
            }
            return responses;
        } catch (IOException | InterruptedException e) {
            throw new GeminiClientException("Stream generation HTTP request failed", e);
        }
    }

    /**
     * Generates content using streaming and provides each chunk to a callback
     * function as it arrives, allowing for real-time display or processing.
     *
     * @param modelId The Gemini model to use
     * @param requestPayload The request containing prompt and configuration
     * @param apiKey API key for authentication
     * @param chunkCallback Callback function that receives each response chunk
     * as it arrives
     * @throws GeminiClientException If the API request fails
     */
    public void streamGenerateContentWithCallback(
            String modelId,
            Request requestPayload,
            String apiKey,
            Consumer<Response> chunkCallback) throws GeminiClientException {

        String jsonPayload;
        try {
            jsonPayload = objMapper.writeValueAsString(requestPayload);
        } catch (JsonProcessingException e) {
            throw new GeminiClientException("Failed to serialize request payload for streaming", e);
        }

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(buildModelEndpoint(modelId, GenerationMethods.streamGenerateContent, apiKey)))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(jsonPayload))
                .build();

        try {
            HttpResponse<InputStream> httpResponse = send(req, HttpResponse.BodyHandlers.ofInputStream(), requestTimeout);

            if (httpResponse.statusCode() >= 200 && httpResponse.statusCode() < 300) {
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(IdleTimeoutInputStream.wrap(httpResponse.body(), streamIdleTimeout), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        if (line.startsWith("data: ")) {
                            String dataContent = line.substring("data: ".length()).trim();
                            if (!dataContent.isEmpty()) {
                                try {
                                    Response streamChunk = objMapper.readValue(dataContent, Response.class);
                                    // Process the chunk immediately via callback
                                    chunkCallback.accept(streamChunk);
                                } catch (JsonProcessingException e) {
                                    System.err.println("Warning: Failed to parse SSE data chunk: " + e.getMessage());
                                }
                            }
                        }
                    }
                }
            } else {
                // Handle non-2xx HTTP status for the stream request itself
                String errorBodyString;
                try (InputStream errorStream = httpResponse.body(); ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
                    byte[] buffer = new byte[1024];
                    int bytesRead;
                    while ((bytesRead = errorStream.read(buffer)) != -1) {
                        baos.write(buffer, 0, bytesRead);
                    }
                    errorBodyString = baos.toString(StandardCharsets.UTF_8);
                }

                // Try to parse error response
                try {
                    Response errorApiResponse = objMapper.readValue(errorBodyString, Response.class);
                    if (errorApiResponse.error() != null) {
                        throw new GeminiClientException(
                                "Stream generation API request failed with HTTP status " + httpResponse.statusCode()
                                + ". API Error: " + errorApiResponse.error().message());
                    }
                } catch (JsonProcessingException e) {
                    throw new GeminiClientException(
                            "Stream generation API request failed with HTTP status " + httpResponse.statusCode()
                            + ". Body: " + errorBodyString, e);
                }
            }
        } catch (IOException | InterruptedException e) {
            throw new GeminiClientException("Stream generation HTTP request failed", e);
        }
    }

    // ========================================================================
    // NEW OAuth-Compatible Methods (using AuthenticationProvider)
    // ========================================================================

    /**
     * Generates content using the specified authentication provider (supports both API key and OAuth).
     *
     * @param modelId The Gemini model to use
     * @param requestPayload The request containing prompt and configuration
     * @param authProvider Authentication provider (ApiKeyAuthProvider or BearerTokenAuthProvider)
     * @return Response object containing the generated content
     * @throws GeminiClientException If the API request fails
     */
    public Response generateContent(String modelId, Request requestPayload, AuthenticationProvider authProvider) throws GeminiClientException {
        String jsonPayload;
        try {
            jsonPayload = objMapper.writeValueAsString(requestPayload);
        } catch (JsonProcessingException e) {
            throw new GeminiClientException("Failed to serialize request payload", e);
        }

        GenerationMethods apiMethod = GenerationMethods.generateContent;
        String endpoint = buildModelEndpointWithAuth(modelId, apiMethod, authProvider);

        HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
                .uri(URI.create(endpoint))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(jsonPayload));

        // Apply authentication headers (for OAuth, adds Authorization: Bearer and x-goog-user-project)
        authProvider.applyAuthHeaders(requestBuilder);

        HttpRequest req = requestBuilder.build();

        try {
            HttpResponse<String> res = send(req, HttpResponse.BodyHandlers.ofString(), requestTimeout);
            return parseHttpResponse(res, Response.class);
        } catch (IOException | InterruptedException e) {
            throw new GeminiClientException("Generate content HTTP request failed", e);
        }
    }

    /**
     * Uploads a file using the specified authentication provider (supports both API key and OAuth).
     *
     * @param localFilePath Path to the local file to upload
     * @param displayName Display name for the uploaded file
     * @param authProvider Authentication provider (ApiKeyAuthProvider or BearerTokenAuthProvider)
     * @return UploadedFile object containing file metadata and URI
     * @throws GeminiClientException If the API request fails
     * @throws IOException If file operations fail
     */
    public UploadedFile uploadFile(Path localFilePath, String displayName, AuthenticationProvider authProvider) throws GeminiClientException, IOException {
        if (!Files.exists(localFilePath)) {
            throw new FileNotFoundException("Upload file not found: " + localFilePath);
        }
        long fileSize = Files.size(localFilePath);
        String mimeType = detectMimeType(localFilePath);
        String effectiveDisplayName = (displayName != null && !displayName.isBlank()) ? displayName : localFilePath.getFileName().toString();

        // Step 1: Start Resumable Upload
        String uploadUri = startUploadSessionWithAuth(fileSize, mimeType, effectiveDisplayName, authProvider);

        // Step 2: Upload Bytes and Finalize
        return uploadFileBytesWithAuth(uploadUri, localFilePath, fileSize, authProvider);
    }

    /**
     * Gets the status of an uploaded file using the specified authentication provider.
     *
     * @param fileName The file name (e.g., "files/abc123xyz")
     * @param authProvider Authentication provider (ApiKeyAuthProvider or BearerTokenAuthProvider)
     * @return UploadedFile object containing file status and metadata
     * @throws GeminiClientException If the API request fails
     */
    public UploadedFile getFileStatus(String fileName, AuthenticationProvider authProvider) throws GeminiClientException {
        String baseEndpoint = "https://generativelanguage.googleapis.com/v1beta/" + fileName;
        String endpointUrl = authProvider.buildAuthenticatedEndpoint(baseEndpoint);

        HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
                .uri(URI.create(endpointUrl))
                .GET();

        // Apply authentication headers
        authProvider.applyAuthHeaders(requestBuilder);

        HttpRequest req = requestBuilder.build();

        try {
            HttpResponse<String> res = send(req, HttpResponse.BodyHandlers.ofString(), requestTimeout);

            if (res.statusCode() == 200) {
                try {
                    UploadedFile fileStatus = objMapper.readValue(res.body(), UploadedFile.class);
                    return fileStatus;
                } catch (JsonProcessingException e) {
                    throw new GeminiClientException("Failed to parse file status response", e, res);
                }
            } else {
                throw new GeminiClientException("Failed to get file status", null, res);
            }
        } catch (IOException | InterruptedException e) {
            throw new GeminiClientException("HTTP request for file status failed", e);
        }
    }

    /**
     * Generates content using streaming with the specified authentication provider.
     *
     * @param modelId The Gemini model to use
     * @param requestPayload The request containing prompt and configuration
     * @param authProvider Authentication provider (ApiKeyAuthProvider or BearerTokenAuthProvider)
     * @return List of Response objects representing each chunk of the stream
     * @throws GeminiClientException If the API request fails
     */
    public List<Response> streamGenerateContent(String modelId, Request requestPayload, AuthenticationProvider authProvider) throws GeminiClientException {
        String jsonPayload;
        try {
            jsonPayload = objMapper.writeValueAsString(requestPayload);
        } catch (JsonProcessingException e) {
            throw new GeminiClientException("Failed to serialize request payload for streaming", e);
        }

        String endpoint = buildModelEndpointWithAuth(modelId, GenerationMethods.streamGenerateContent, authProvider);

        HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
                .uri(URI.create(endpoint))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(jsonPayload));

        // Apply authentication headers
        authProvider.applyAuthHeaders(requestBuilder);

        HttpRequest req = requestBuilder.build();

        List<Response> responses = new ArrayList<>();
        try {
            HttpResponse<InputStream> httpResponse = send(req, HttpResponse.BodyHandlers.ofInputStream(), requestTimeout);

            if (httpResponse.statusCode() >= 200 && httpResponse.statusCode() < 300) {
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(IdleTimeoutInputStream.wrap(httpResponse.body(), streamIdleTimeout), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        if (line.startsWith("data: ")) {
                            String dataContent = line.substring("data: ".length()).trim();
                            if (!dataContent.isEmpty()) {
                                try {
                                    Response streamChunk = objMapper.readValue(dataContent, Response.class);
                                    responses.add(streamChunk);
                                } catch (JsonProcessingException e) {
                                    System.err.println("Warning: Failed to parse SSE data chunk: " + e.getMessage());
                                }
                            }
                        }
                    }
                }
            } else {
                String errorBodyString;
                try (InputStream errorStream = httpResponse.body(); ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
                    byte[] buffer = new byte[1024];
                    int bytesRead;
                    while ((bytesRead = errorStream.read(buffer)) != -1) {
                        baos.write(buffer, 0, bytesRead);
                    }
                    errorBodyString = baos.toString(StandardCharsets.UTF_8);
                }

                try {
                    Response errorApiResponse = objMapper.readValue(errorBodyString, Response.class);
                    if (errorApiResponse.error() != null) {
                        throw new GeminiClientException(
                                "Stream generation API request failed with HTTP status " + httpResponse.statusCode()
                                + ". API Error: " + errorApiResponse.error().message(), (Throwable) null);
                    }
                } catch (JsonProcessingException e) {
                    throw new GeminiClientException(
                            "Stream generation API request failed with HTTP status " + httpResponse.statusCode()
                            + ". Body: " + errorBodyString, e);
                }
            }
            return responses;
        } catch (IOException | InterruptedException e) {
            throw new GeminiClientException("Stream generation HTTP request failed", e);
        }
    }

    /**
     * Generates content using streaming with callback and the specified authentication provider.
     *
     * @param modelId The Gemini model to use
     * @param requestPayload The request containing prompt and configuration
     * @param authProvider Authentication provider (ApiKeyAuthProvider or BearerTokenAuthProvider)
     * @param chunkCallback Callback function that receives each response chunk as it arrives
     * @throws GeminiClientException If the API request fails
     */
    public void streamGenerateContentWithCallback(
            String modelId,
            Request requestPayload,
            AuthenticationProvider authProvider,
            Consumer<Response> chunkCallback) throws GeminiClientException {

        String jsonPayload;
        try {
            jsonPayload = objMapper.writeValueAsString(requestPayload);
        } catch (JsonProcessingException e) {
            throw new GeminiClientException("Failed to serialize request payload for streaming", e);
        }

        String endpoint = buildModelEndpointWithAuth(modelId, GenerationMethods.streamGenerateContent, authProvider);

        HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
                .uri(URI.create(endpoint))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(jsonPayload));

        // Apply authentication headers
        authProvider.applyAuthHeaders(requestBuilder);

        HttpRequest req = requestBuilder.build();

        try {
            HttpResponse<InputStream> httpResponse = send(req, HttpResponse.BodyHandlers.ofInputStream(), requestTimeout);

            if (httpResponse.statusCode() >= 200 && httpResponse.statusCode() < 300) {
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(IdleTimeoutInputStream.wrap(httpResponse.body(), streamIdleTimeout), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        if (line.startsWith("data: ")) {
                            String dataContent = line.substring("data: ".length()).trim();
                            if (!dataContent.isEmpty()) {
                                try {
                                    Response streamChunk = objMapper.readValue(dataContent, Response.class);
                                    chunkCallback.accept(streamChunk);
                                } catch (JsonProcessingException e) {
                                    System.err.println("Warning: Failed to parse SSE data chunk: " + e.getMessage());
                                }
                            }
                        }
                    }
                }
            } else {
                String errorBodyString;
                try (InputStream errorStream = httpResponse.body(); ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
                    byte[] buffer = new byte[1024];
                    int bytesRead;
                    while ((bytesRead = errorStream.read(buffer)) != -1) {
                        baos.write(buffer, 0, bytesRead);
                    }
                    errorBodyString = baos.toString(StandardCharsets.UTF_8);
                }

                try {
                    Response errorApiResponse = objMapper.readValue(errorBodyString, Response.class);
                    if (errorApiResponse.error() != null) {
                        throw new GeminiClientException(
                                "Stream generation API request failed with HTTP status " + httpResponse.statusCode()
                                + ". API Error: " + errorApiResponse.error().message());
                    }
                } catch (JsonProcessingException e) {
                    throw new GeminiClientException(
                            "Stream generation API request failed with HTTP status " + httpResponse.statusCode()
                            + ". Body: " + errorBodyString, e);
                }
            }
        } catch (IOException | InterruptedException e) {
            throw new GeminiClientException("Stream generation HTTP request failed", e);
        }
    }

    // --- Private Helper Methods for OAuth Upload ---

    private String startUploadSessionWithAuth(long fileSize, String mimeType, String effectiveDisplayName, AuthenticationProvider authProvider) throws GeminiClientException, IOException {
        String startUploadUrl = buildUploadStartEndpointWithAuth(authProvider);
        var startRequestInfo = new UploadStartRequest.FileInfo().displayName(effectiveDisplayName);
        var startRequestPayload = new UploadStartRequest().file(startRequestInfo);
        String startJsonPayload;
        try {
            startJsonPayload = objMapper.writeValueAsString(startRequestPayload);
        } catch (JsonProcessingException e) {
            throw new GeminiClientException("Failed to serialize upload start request", e);
        }

        HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
                .uri(URI.create(startUploadUrl))
                .POST(HttpRequest.BodyPublishers.ofString(startJsonPayload))
                .header("Content-Type", "application/json")
                .header("X-Goog-Upload-Protocol", "resumable")
                .header("X-Goog-Upload-Command", "start")
                .header("X-Goog-Upload-Header-Content-Length", String.valueOf(fileSize))
                .header("X-Goog-Upload-Header-Content-Type", mimeType);

        // Apply authentication headers
        authProvider.applyAuthHeaders(requestBuilder);

        HttpRequest startReq = requestBuilder.build();

        try {
            System.out.println("Starting file upload for: " + effectiveDisplayName + " (" + mimeType + ", " + fileSize + " bytes)");
            HttpResponse<String> startRes = send(startReq, HttpResponse.BodyHandlers.ofString(), requestTimeout);
            if (startRes.statusCode() != 200) {
                throw new GeminiClientException("Failed to start file upload", null, startRes);
            }
            Optional<String> uploadUriOpt = startRes.headers().firstValue("X-Goog-Upload-Url");
            if (uploadUriOpt.isEmpty()) {
                uploadUriOpt = startRes.headers().firstValue("x-goog-upload-url");
            }
            if (uploadUriOpt.isEmpty()) {
                throw new GeminiClientException("Could not find 'X-Goog-Upload-Url' header", null, startRes);
            }
            return uploadUriOpt.get().trim();
        } catch (IOException | InterruptedException e) {
            throw new GeminiClientException("HTTP request failed during upload start", e);
        }
    }

    private UploadedFile uploadFileBytesWithAuth(String uploadUri, Path localFilePath, long fileSize, AuthenticationProvider authProvider) throws GeminiClientException, IOException {
        HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
                .uri(URI.create(uploadUri))
                .POST(HttpRequest.BodyPublishers.ofFile(localFilePath))
                .header("X-Goog-Upload-Offset", "0")
                .header("X-Goog-Upload-Command", "upload, finalize");

        // Apply authentication headers (note: resumable upload URI might already have auth, but we apply headers for consistency)
        authProvider.applyAuthHeaders(requestBuilder);

        HttpRequest uploadReq = requestBuilder.build();

        try {
            System.out.println("Uploading file content...");
            HttpResponse<String> uploadRes = send(uploadReq, HttpResponse.BodyHandlers.ofString(), uploadTimeout);
            if (uploadRes.statusCode() != 200) {
                String errorDetails = tryParseErrorDetails(uploadRes.body());
                throw new GeminiClientException("File upload failed. " + errorDetails, null, uploadRes);
            }
            try {
                FileUploadResponse finalResponse = objMapper.readValue(uploadRes.body(), FileUploadResponse.class);
                if (finalResponse == null || finalResponse.file() == null || finalResponse.file().uri() == null) {
                    throw new GeminiClientException("Upload successful but failed to parse file URI from response", null, uploadRes);
                }
                System.out.println("File upload successful!");
                return finalResponse.file();
            } catch (JsonProcessingException e) {
                throw new GeminiClientException("Upload successful but failed to parse response JSON", e, uploadRes);
            }
        } catch (IOException | InterruptedException e) {
            throw new GeminiClientException("HTTP request failed during file content upload", e);
        }
    }

}
