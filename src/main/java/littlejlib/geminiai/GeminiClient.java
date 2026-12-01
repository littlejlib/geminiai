package littlejlib.geminiai;

import com.fasterxml.jackson.databind.ObjectMapper;
import littlejlib.geminiai.api1.*; // Main API POJOs
import littlejlib.geminiai.response.*; // Specific response types
import littlejlib.geminiai.service.GeminiApiService;
import littlejlib.geminiai.service.CacheService;
import littlejlib.geminiai.service.DesktopService;
import littlejlib.geminiai.service.ResponseHandler;

import java.io.IOException;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;

import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import littlejlib.geminiai.api1.Error;
import littlejlib.geminiai.api1.upload.UploadedFile;

@Command(name = "gemini-cli",
        mixinStandardHelpOptions = true,
        version = "Gemini CLI 1.6 (Refactored + Upload)", // Updated version
        description = "Interacts with the Google Gemini API. Supports text prompts, file uploads, listing models, and response caching.")
public class GeminiClient implements Callable<Integer> {

    // --- Picocli Options (Simplified Structure) ---
    @Option(names = {"-k", "--key"}, description = "Gemini API Key. Can also be set via GEMINI_API_KEY environment variable.", required = false)
    private String apiKey;

    @Option(names = {"-m", "--model"}, description = "The Gemini model to use for generation.", defaultValue = Constants.DEFAULT_MODEL)
    private String model;

    @Parameters(index = "0..*", description = "The prompt text to send to the Gemini model. Can be combined with file input.")
    private List<String> promptWords;

    // File Input Options
    @Option(names = {"--file-uri"}, description = "URI of a *pre-existing* remote file (e.g., gs://...). Requires --mime-type. Conflicts with --upload-file.")
    private String fileUri;

    @Option(names = {"--upload-file"}, description = "Path to a *local* file to upload before generation. Requires --mime-type. Conflicts with --file-uri.")
    private Path localUploadPath; // Use Path directly

    @Option(names = {"--mime-type"}, description = "MIME type for the file specified via --file-uri or --upload-file. Required if using file input.")
    private String mimeType;

    @Option(names = {"--display-name"}, description = "Optional display name for the file when using --upload-file.")
    private String uploadDisplayName;

    // Cache & Output Control Options
    @Option(names = {"--save-response"}, description = "Save the successful AI response text to the cache folder.")
    private boolean saveResponse = false;

    @Option(names = {"--open-last"}, description = "Open the saved response file after a successful save (requires --save-response).")
    private boolean openLast = false;

    // Utility Action Options
    @Option(names = {"-l", "--list-models"}, description = "List available Gemini models and exit.")
    private boolean listModels;

    @Option(names = {"--clear-cache"}, description = "Clear all saved responses from the cache folder and exit.")
    private boolean clearCache = false;

    @Option(names = {"--open-cache"}, description = "Open the cache folder in the system file explorer and exit.")
    private boolean openCache = false;

    @Option(names = {"--last-response"}, description = "Print the content of the most recent response from the cache and exit.")
    private boolean lastResponse = false;

    @Option(names = {"--upload-only"}, description = "Upload the file specified by --upload-file, print its URI, and exit.")
    private boolean uploadOnly = false;

    @Option(names = {"--stream"}, description = "Enable streaming mode for content generation.")
    private boolean streamMode = false;
    
    // Add this option to GeminiClient.java
    @Option(names = {"--show-stream"}, description = "Display content chunks as they arrive (requires --stream).")
    private boolean showStreamProgress = false;
    
    @Option(names = {"--output-file"}, description = "Save a copy of the output to the file.")
    private Path output = null;


    // --- Services ---
    private final GeminiApiService apiService;
    private final CacheService cacheService;
    private final ResponseHandler responseHandler;
    // DesktopService has only static methods

    // --- Instance Variables ---
    private String effectiveApiKey;

    // --- Constructor ---
    // Initializes services using shared HttpClient and ObjectMapper
    public GeminiClient() {
        // Consider dependency injection framework for larger apps
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(java.time.Duration.ofSeconds(30)).build();
        ObjectMapper objMapper = new ObjectMapper()
                .configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

        this.apiService = new GeminiApiService(httpClient, objMapper);
        this.cacheService = new CacheService();
        this.responseHandler = new ResponseHandler();
    }

    // Entry point called by Picocli
    @Override
    public Integer call() throws Exception { // Allow exceptions to bubble up

        // --- Handle Standalone Utility Actions ---
        if (handleUtilityActions()) {
            return 0; // Exit code 0 for successful utility actions
        }

        // --- API Key Validation ---
        this.effectiveApiKey = getApiKey();
        if (this.effectiveApiKey == null) {
            System.err.println("Error: Gemini API Key not provided or found. Use -k/--key or GEMINI_API_KEY env var.");
            return 1;
        }

        // --- Handle Upload-Only Action ---
        if (uploadOnly) {
            return handleUploadOnly();
        }

        // --- Main Generation Flow ---
        return handleGeneration();
    }

    // --- Helper Methods for call() ---
    private boolean handleUtilityActions() {
        if (clearCache) {
            cacheService.clearCacheFolder();
            return true;
        }
        if (openCache) {
            DesktopService.openPath(cacheService.getCacheDir());
            return true;
        }
        if (lastResponse) {
            cacheService.printLastResponseContent();
            return true;
        }
        if (listModels) {
            // API key check happens later, but listModels needs it too
            this.effectiveApiKey = getApiKey();
            if (this.effectiveApiKey == null) {
                System.err.println("Error: API Key required for --list-models.");
                // Can't return exit code here, let it fall through to main validation
            } else {
                return handleListModels(); // Returns true if handled, false if error
            }
        }
        return false; // No utility action handled
    }

    private boolean handleListModels() {
        System.out.println("Fetching available models...");
        try {
            Models modelsResponse = apiService.listModels(this.effectiveApiKey);
            if (modelsResponse.models() != null && !modelsResponse.models().isEmpty()) {
                System.out.println("--------------------------------------------------");
                for (Model m : modelsResponse.models()) {
                    System.out.printf("Name: %s\n", m.name());
                    System.out.printf("  Display Name: %s\n", m.displayName());
                    System.out.printf("  Description: %s\n", m.description());
                    System.out.printf("  Input Limit: %d tokens\n", m.inputTokenLimit());
                    System.out.printf("  Output Limit: %d tokens\n", m.outputTokenLimit());
                    System.out.printf("  Supported Methods: %s\n", m.supportedGenerationMethods() != null ? String.join(", ", m.supportedGenerationMethods()) : "N/A");
                    System.out.println("--------------------------------------------------");
                }
            } else {
                System.out.println("No models found or API returned empty list.");
            }
            return true; // Handled successfully
        } catch (GeminiClientException e) {
            printError("Error fetching models", e);
            return false; // Indicate error, call() will return 1
        }
    }

    private int handleUploadOnly() {
        if (localUploadPath == null) {
            System.err.println("Error: --upload-only requires --upload-file <path>.");
            return 1;
        }
        try {
            UploadedFile uploadedFile = apiService.uploadFile(localUploadPath, uploadDisplayName, this.effectiveApiKey);
            System.out.println("File uploaded successfully.");
            System.out.println("URI: " + uploadedFile.uri());
            System.out.println("Name: " + uploadedFile.name());
            System.out.println("MIME Type: " + uploadedFile.mimeType());
            System.out.println("Size: " + uploadedFile.sizeBytes() + " bytes");
            return 0; // Success
        } catch (GeminiClientException | IOException e) {
            printError("Error during file upload", e);
            return 1; // Failure
        }
    }

    /**
     * Handles the main generation flow after command line validation.
     *
     * @return Exit code (0 for success, 1 for error)
     */
    private int handleGeneration() {
        // --- Input Validation ---
        boolean hasPrompt = promptWords != null && !promptWords.isEmpty();
        boolean useRemoteFile = fileUri != null && !fileUri.isBlank();
        boolean useLocalUpload = localUploadPath != null;
        boolean hasMimeType = mimeType != null && !mimeType.isBlank();

        if (!hasPrompt && !useRemoteFile && !useLocalUpload) {
            System.err.println("Error: You must provide prompt text and/or file input (--file-uri or --upload-file).");
            CommandLine.usage(this, System.err);
            return 1;
        }
        if (useRemoteFile && useLocalUpload) {
            System.err.println("Error: --file-uri and --upload-file cannot be used together.");
            return 1;
        }
        if ((useRemoteFile || useLocalUpload) && !hasMimeType) {
            System.err.println("Error: --mime-type is required when using --file-uri or --upload-file.");
            return 1;
        }
        if (openLast && !saveResponse) {
            System.err.println("Warning: --open-last requires --save-response. File will not be opened.");
            openLast = false;
        }

        // Validate streaming options
        if (showStreamProgress && !streamMode) {
            System.err.println("Warning: --show-stream requires --stream. Will not show streaming progress.");
            showStreamProgress = false;
        }

        // --- Upload File (if needed) ---
        UploadedFile uploadedFileInfo = null; // Store the whole object
        String remoteFileUri = null;          // Store explicitly provided remote URI

        if (useLocalUpload) {
            try {
                uploadedFileInfo = apiService.uploadFile(localUploadPath, uploadDisplayName, this.effectiveApiKey);
                // Log what we got
                System.out.println("Uploaded File Info - Name: " + uploadedFileInfo.name() + ", URI: " + uploadedFileInfo.uri());

                // Validate we got at least a name
                if (uploadedFileInfo.name() == null || uploadedFileInfo.name().isBlank()) {
                    System.err.println("Error: Upload succeeded but did not return a file name.");
                    return 1;
                }

            } catch (GeminiClientException | IOException e) {
                printError("Error during file upload", e);
                return 1;
            }
        } else if (useRemoteFile) {
            remoteFileUri = fileUri; // Use the directly provided URI
            System.out.println("Using provided file URI: " + remoteFileUri);
        }

        // --- Build Request Parts ---
        List<Part> requestParts;
        try {
            requestParts = buildRequestParts(uploadedFileInfo, remoteFileUri, hasPrompt);
        } catch (GeminiClientException | InterruptedException e) {
            printError("Error building request parts", e);
            return 1;
        }

        // --- Create Request ---
        Request requestPayload = createGenerationRequest(requestParts);

        // --- Call API & Handle Response ---
        System.out.println("Sending request to model: " + model + (streamMode ? " (streaming)" : ""));

        GeminiGenericResponse result;
        try {
            Response apiResponse;
            if (streamMode) {
                // Use streaming mode
                List<Response> streamedResponses;

                if (showStreamProgress) {
                    // If show-stream is enabled, display each chunk as it arrives
                    System.out.println("\n--- Streaming Response ---");
                    streamedResponses = new ArrayList<>();

                    // Get chunks one by one and process them immediately
                    apiService.streamGenerateContentWithCallback(
                            model,
                            requestPayload,
                            this.effectiveApiKey,
                            // Process each chunk as it arrives
                            (Response chunk) -> {
                                streamedResponses.add(chunk);
                                // Extract and display text from this chunk
                                if (chunk.candidates() != null && !chunk.candidates().isEmpty()) {
                                    Candidate candidate = chunk.candidates().get(0);
                                    if (candidate.content() != null && candidate.content().parts() != null) {
                                        for (Part part : candidate.content().parts()) {
                                            if (part.text() != null && !part.text().isEmpty()) {
                                                System.out.print(part.text()); // Print without newline to show continuous text
                                                System.out.flush(); // Ensure output is displayed immediately
                                            }
                                        }
                                    }
                                }
                            }
                    );
                    System.out.println("\n--- End of Streaming Response ---\n");
                } else {
                    // Standard streaming without showing progress
                    streamedResponses = apiService.streamGenerateContent(model, requestPayload, this.effectiveApiKey);
                }

                if (streamedResponses.isEmpty()) {
                    System.err.println("Warning: Streaming mode returned no data chunks.");
                }

                // Combine all the chunks into a single response
                apiResponse = combineStreamedResponses(streamedResponses);
            } else {
                // Use standard non-streaming mode
                apiResponse = apiService.generateContent(model, requestPayload, this.effectiveApiKey);
            }

            // Handle the response using the existing ResponseHandler
            result = responseHandler.handleApiResponse(apiResponse);
        } catch (GeminiClientException e) {
            result = new ExceptionOccured(e);
        }

        // --- Process Result ---
        int exitCode = processResult(result);
        return exitCode;
    }

    /**
     * Builds the request parts (text and/or file) for the Gemini API request.
     *
     * @param uploadedFileInfo Information about an uploaded file, if any
     * @param remoteFileUri Direct file URI if provided, if any
     * @param hasPrompt Whether there is a text prompt to include
     * @return List of request parts
     * @throws GeminiClientException If there's an error preparing the request
     * @throws InterruptedException If interrupted during file status polling
     */
    private List<Part> buildRequestParts(UploadedFile uploadedFileInfo, String remoteFileUri, boolean hasPrompt)
            throws GeminiClientException, InterruptedException {
        List<Part> requestParts = new ArrayList<>();

        // Create FileData based on available info
        FileData fileData = null;

        // After uploading the file
        if (uploadedFileInfo != null) {
            String fileName = uploadedFileInfo.name();

            // Check file status and wait for ACTIVE state
            System.out.println("Checking file status...");

            // Poll file status until ACTIVE (with timeout)
            int maxAttempts = 10;
            int attempt = 0;
            boolean isActive = false;

            while (!isActive && attempt < maxAttempts) {
                // Get file status
                UploadedFile fileStatus = apiService.getFileStatus(fileName, this.effectiveApiKey);
                String status = fileStatus.state();

                System.out.println("File status: " + status);

                if ("ACTIVE".equals(status)) {
                    isActive = true;
                    // Update our file info with the latest data
                    uploadedFileInfo = fileStatus;
                } else if ("FAILED".equals(status)) {
                    throw new GeminiClientException("File processing failed: "
                            + (fileStatus.error() != null ? fileStatus.error().message() : "Unknown error"));
                } else {
                    // Wait before checking again using exponential backoff
                    long delayMs = (long) (100 * Math.pow(2, attempt)); // Correctly use Math.pow instead of ^
                    System.out.println("File still processing, waiting " + delayMs + "ms...");
                    Thread.sleep(delayMs);
                    attempt++;
                }
            }

            if (!isActive) {
                throw new GeminiClientException("File did not become active after " + maxAttempts + " attempts");
            }

            // Now file is ACTIVE, use the URI from the status check
            String effectiveMimeType = this.mimeType != null && !this.mimeType.isBlank()
                    ? this.mimeType
                    : uploadedFileInfo.mimeType();

            if (effectiveMimeType == null || effectiveMimeType.isBlank()) {
                throw new GeminiClientException("MIME type not available for file: " + fileName);
            }

            fileData = new FileData()
                    .mimeType(effectiveMimeType)
                    .fileUri(uploadedFileInfo.uri());

            System.out.println("File is ACTIVE. Using URI: " + uploadedFileInfo.uri());
        } else if (remoteFileUri != null) {
            // For remote URIs, we must provide the MIME type
            if (this.mimeType == null || this.mimeType.isBlank()) {
                throw new GeminiClientException("MIME type is required for remote file URI");
            }

            fileData = new FileData().mimeType(mimeType).fileUri(remoteFileUri);
            System.out.println("Building FileData part using provided URI: " + remoteFileUri);
        }

        // Add the FileData part if constructed
        if (fileData != null) {
            Part filePart = new Part().fileData(fileData);
            requestParts.add(filePart);
        }

        // Add text part if needed
        if (hasPrompt) {
            String prompt = String.join(" ", promptWords);
            Part textPart = new Part().text(prompt);
            requestParts.add(textPart);
        }

        return requestParts;
    }

    // buildRequestParts uses the identifier passed to it, which is now correctly set to uploadedFile.uri()
    private List<Part> buildRequestParts(String fileIdentifier, boolean hasPrompt) {
        List<Part> requestParts = new ArrayList<>();
        if (fileIdentifier != null) {
            FileData fileData = new FileData().mimeType(mimeType).fileUri(fileIdentifier); // Uses the identifier passed in
            Part filePart = new Part().fileData(fileData);
            requestParts.add(filePart);
        }

        if (hasPrompt) {
            String prompt = String.join(" ", promptWords);
            Part textPart = new Part().text(prompt);
            requestParts.add(textPart);
        }
        return requestParts;
    }

    private Request createGenerationRequest(List<Part> parts) {
        var content = new Content().
                parts(parts).
                role("user");

        var genConfig = new GenerationConfig().
                temperature(0.9). // Make configurable?
                maxOutputTokens(8192); // Make configurable?

        var request = new Request().
                contents(List.of(content)).
                generationConfig(genConfig);

        // Apply default safety settings
        var safetySettings = new ArrayList<SafetySetting>();
        for (var category : HarmCategory.values()) {
            var setting = new SafetySetting().
                    category(category.fullName).
                    threshold(SafetyThreshold.BLOCK_MEDIUM_AND_ABOVE.value);
            safetySettings.add(setting);
        }
        request.safetySettings(safetySettings);
        return request;
    }

    private int processResult(GeminiGenericResponse result) {
        int exitCode = 0;
        Optional<Path> savedFilePath = Optional.empty();

        try {
            if(output!=null){
                boolean isRelative = !output.isAbsolute();
                // If relative, normalize against user.dir

                if (isRelative) {
                    Path currentDir = Paths.get(System.getProperty("user.dir"));
                    output = currentDir.resolve(output).normalize();
                } else {
                    output = output.normalize();
                }
            }
            Files.createDirectories(output.getParent());
        } catch (Exception e) {
            System.err.println("Error in parsing outfile location "+output);
            output = null;
            e.printStackTrace();
        }
        
        
        System.out.println(); // Add a newline for better separation before output

        switch (result) {
            case AIResponse ai_resp -> {
                System.out.println("--- Gemini Response ---");
                System.out.println(ai_resp.responseText());
                System.out.println("-----------------------");
                // Usage info already printed by handler
                if (saveResponse) {
                    savedFilePath = cacheService.saveResponseToFile(ai_resp.responseText());
                }
                if(output!=null){
                    try {
                        Files.writeString(output, ai_resp.responseText(), StandardCharsets.UTF_8);
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
                
            }
            case APIError api_err -> {
                System.err.println("--- API Error ---");
                System.err.println("Code: " + api_err.error().code());
                System.err.println("Message: " + api_err.error().message());
                System.err.println("Status: " + api_err.error().status());
                if (api_err.error().details() != null && !api_err.error().details().isEmpty()) {
                    System.err.println("Details: " + api_err.error().details());
                }
                System.err.println("-----------------");
                exitCode = 1;
            }
            case EmptyResponse empty_resp -> {
                System.err.println("--- Empty Response ---");
                // Warnings already printed by handler
                System.err.println("--------------------");
                exitCode = 1; // Treat empty/blocked as error exit code
            }
            case ExceptionOccured exp -> {
                printError("--- Client Exception ---", exp.exception());
                exitCode = 1;
            }
        }

        // Handle opening last saved file
        if (openLast && savedFilePath.isPresent()) {
            DesktopService.openPath(savedFilePath.get());
        } else if (openLast && exitCode == 0 && !saveResponse) {
            // If openLast was true but saveResponse was false (or saving failed), remind user.
            System.out.println("(Note: --open-last was specified, but response was not saved)");
        }
        
        
        
        

        return exitCode;
    }

    // --- Utility Methods ---
    private String getApiKey() {
        if (apiKey != null && !apiKey.isBlank()) {
            return apiKey;
        }
        String envKey = System.getenv("GEMINI_API_KEY");
        if (envKey != null && !envKey.isBlank()) {
            return envKey;
        }
        return null;
    }

    private void printError(String context, Throwable exception) {
        System.err.println(context);
        System.err.println("Error: " + exception.getMessage());
        if (exception instanceof GeminiClientException gce && gce.getHttpResponse() != null) {
            System.err.println("HTTP Status: " + gce.getHttpResponse().statusCode());
            // Avoid printing full body in generic errors
            // Object body = gce.getHttpResponse().body();
            // if (body instanceof String sBody && !sBody.isBlank()) {
            //     System.err.println("Response Body Snippet: " + (sBody.length() > 150 ? sBody.substring(0, 150) + "..." : sBody));
            // }
        }
        // Optionally print stack trace for debugging
        // exception.printStackTrace(System.err);
        if (!context.startsWith("---")) {
            System.err.println("----------------------"); // Add separator if not already framed
        }
    }

    // --- Main Method ---
    public static void main(String[] args) {
        // Example of how to run the test (replace "YOUR_API_KEY" or ensure env var is set)
        // String apiKeyFromEnv = System.getenv("GEMINI_API_KEY");
        // if (args.length == 1 && args[0].equalsIgnoreCase("--test-transcribe") && apiKeyFromEnv != null) {
        //     testTranscription(apiKeyFromEnv);
        //     System.exit(0);
        // } else if (args.length == 1 && args[0].equalsIgnoreCase("--test-transcribe")) {
        //      System.err.println("To run test, set GEMINI_API_KEY environment variable.");
        //      System.exit(1);
        // }

        // Standard execution
        int exitCode = new CommandLine(new GeminiClient()).execute(args);
        System.exit(exitCode);
    }

    /**
     * Combines multiple streamed response chunks into a single Response object.
     *
     * @param streamedResponses List of response chunks from streaming API
     * @return A single combined Response object
     */
    private Response combineStreamedResponses(List<Response> streamedResponses) {
        if (streamedResponses == null || streamedResponses.isEmpty()) {
            return new Response(); // Return empty response if no chunks
        }

        StringBuilder combinedTextContent = new StringBuilder();
        List<SafetyRating> lastSafetyRatings = new ArrayList<>();
        String lastFinishReason = null;
        UsageMetadata lastUsageMetadata = null;
        PromptFeedback firstPromptFeedback = null;
        Error streamError = null;
        Integer lastIndex = null;
        CitationMetadata lastCitationMetadata = null;

        // First, check for any error chunks
        for (Response chunk : streamedResponses) {
            // Capture first non-null prompt feedback
            if (chunk.promptFeedback() != null && firstPromptFeedback == null) {
                firstPromptFeedback = chunk.promptFeedback();
            }

            // Check for error object within a chunk
            if (chunk.error() != null) {
                streamError = chunk.error();
                System.err.println("Error chunk received in stream: " + streamError.message());
                break; // Stop processing on error
            }
        }

        // If an error chunk was found, prioritize it
        if (streamError != null) {
            return new Response().error(streamError).promptFeedback(firstPromptFeedback);
        }

        // Process all chunks to collect text and metadata
        for (Response chunk : streamedResponses) {
            if (chunk.candidates() != null && !chunk.candidates().isEmpty()) {
                Candidate currentCandidate = chunk.candidates().get(0);

                // Extract text from the candidate
                if (currentCandidate.content() != null && currentCandidate.content().parts() != null) {
                    for (Part part : currentCandidate.content().parts()) {
                        if (part.text() != null && !part.text().isEmpty()) {
                            combinedTextContent.append(part.text());
                        }
                    }
                }

                // Capture latest metadata
                if (currentCandidate.finishReason() != null) {
                    lastFinishReason = currentCandidate.finishReason();
                }
                if (currentCandidate.safetyRatings() != null && !currentCandidate.safetyRatings().isEmpty()) {
                    lastSafetyRatings = currentCandidate.safetyRatings();
                }
                if (currentCandidate.index() != null) {
                    lastIndex = currentCandidate.index();
                }
                if (currentCandidate.citationMetadata() != null) {
                    lastCitationMetadata = currentCandidate.citationMetadata();
                }
            }

            // Capture the usage metadata from the last chunk that has it
            if (chunk.usageMetadata() != null) {
                lastUsageMetadata = chunk.usageMetadata();
            }
        }

        // Construct the final response
        Response finalResponse = new Response();
        finalResponse.promptFeedback(firstPromptFeedback);
        finalResponse.usageMetadata(lastUsageMetadata);

        // Only add a candidate if we have text content or a finish reason
        if (combinedTextContent.length() > 0 || lastFinishReason != null) {
            // Create content with combined text
            Content combinedContent = null;
            if (combinedTextContent.length() > 0) {
                Part combinedTextPart = new Part().text(combinedTextContent.toString());
                combinedContent = new Content().parts(List.of(combinedTextPart)).role("model");
            }

            // Create the candidate with all metadata
            Candidate combinedCandidate = new Candidate()
                    .content(combinedContent)
                    .finishReason(lastFinishReason)
                    .safetyRatings(lastSafetyRatings)
                    .index(lastIndex != null ? lastIndex : 0)
                    .citationMetadata(lastCitationMetadata);

            finalResponse.candidates(List.of(combinedCandidate));
        }

        return finalResponse;
    }
}
