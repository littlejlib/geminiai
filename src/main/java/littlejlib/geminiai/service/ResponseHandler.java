package littlejlib.geminiai.service;

import littlejlib.geminiai.api1.*;
import littlejlib.geminiai.response.*;

import java.util.Objects;
import java.util.stream.Collectors;

public class ResponseHandler {

    public GeminiGenericResponse handleApiResponse(Response apiResponse) {
        if (apiResponse == null) {
            // Should not happen if ApiService parsing is correct, but handle defensively
            return new ExceptionOccured(new NullPointerException("Received null API response object"));
        }

        if (apiResponse.error() != null) {
            return new APIError(apiResponse.error(), apiResponse);
        }

        if (apiResponse.candidates() != null && !apiResponse.candidates().isEmpty()) {
            Candidate firstCandidate = apiResponse.candidates().get(0);
            // Try to extract text content
            if (firstCandidate.content() != null && firstCandidate.content().parts() != null && !firstCandidate.content().parts().isEmpty()) {
                String combinedText = firstCandidate.content().parts().stream()
                        .map(Part::text) // Use fluent getter
                        .filter(Objects::nonNull)
                        .collect(Collectors.joining("\n")); // Join parts with newline

                if (!combinedText.isBlank()) { // Check if not empty or just whitespace
                    printUsageInfo(apiResponse.usageMetadata());
                    return new AIResponse(apiResponse, combinedText.strip()); // Strip leading/trailing whitespace
                }
            }
            // If no text, report as EmptyResponse but include finish reason/safety info
            printUsageInfo(apiResponse.usageMetadata()); // Print usage even for empty/blocked
            reportEmptyOrBlocked(firstCandidate);
            return new EmptyResponse(apiResponse);
        }

        // If no error and no candidates, something unexpected happened
        System.err.println("Warning: API response had no error and no candidates.");
        printUsageInfo(apiResponse.usageMetadata());
        return new EmptyResponse(apiResponse); // Treat as empty
    }

    private void reportEmptyOrBlocked(Candidate candidate) {
        String reason = candidate.finishReason();
        if (reason != null && !reason.equals("STOP")) {
            System.err.println("Warning: Generation finished unexpectedly. Reason: " + reason);
            if ("SAFETY".equals(reason) && candidate.safetyRatings() != null && !candidate.safetyRatings().isEmpty()) {
                System.err.println("Safety Ratings: " + candidate.safetyRatings().stream()
                         .map(r -> r.category() + "=" + r.probability())
                         .collect(Collectors.joining(", ")));
            }
        } else if (candidate.content() == null || candidate.content().parts() == null || candidate.content().parts().isEmpty()) {
            // Only print this if reason was STOP or null, otherwise the reason message is enough
             System.err.println("Warning: Received candidate(s) but no text content. Finish Reason: " + (reason != null ? reason : "N/A"));
        }
    }

    private void printUsageInfo(UsageMetadata usage) {
        if (usage != null) {
            System.out.printf("[Usage: Prompt=%d, Candidates=%d, Total=%d tokens",
                usage.promptTokenCount() != null ? usage.promptTokenCount() : 0,
                usage.candidatesTokenCount() != null ? usage.candidatesTokenCount() : 0,
                usage.totalTokenCount() != null ? usage.totalTokenCount() : 0);
            if (usage.thoughtsTokenCount() != null) {
                System.out.printf(", Thoughts=%d", usage.thoughtsTokenCount());
            }
            // Optional detailed usage
            // if (usage.promptTokensDetails() != null && !usage.promptTokensDetails().isEmpty()) {
            //     System.out.print(" | Details: " + usage.promptTokensDetails().stream()
            //         .map(d -> String.format("%s=%d", d.modality(), d.tokenCount() != null ? d.tokenCount() : 0))
            //         .collect(Collectors.joining(", ")));
            // }
            System.out.println("]");
        }
    }
}