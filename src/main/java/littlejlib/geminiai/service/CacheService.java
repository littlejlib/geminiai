package littlejlib.geminiai.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class CacheService {

    private static final String CACHE_SUBDIR_NAME = "littlejlib/geminiai";
    private static final String CACHE_RESPONSES_DIR = "response_cache";
    private static final String RESPONSE_FILE_EXT = ".md";
    private static final DateTimeFormatter TIMESTAMP_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS");

    private Path cacheDir = null; // Lazily initialized

    public Path getCacheDir() {
        if (this.cacheDir == null) {
            String home = System.getProperty("user.home");
            Path baseDir = Path.of(home, CACHE_SUBDIR_NAME);
            this.cacheDir = baseDir.resolve(CACHE_RESPONSES_DIR);
            try {
                Files.createDirectories(this.cacheDir);
            } catch (IOException e) {
                System.err.println("Warning: Could not create cache directory: " + this.cacheDir);
                System.err.println("Error: " + e.getMessage());
                // Allow proceeding, but saving/loading might fail
            }
        }
        return this.cacheDir;
    }

    public Optional<Path> saveResponseToFile(String content) {
        Path dir = getCacheDir();
        if (dir == null) return Optional.empty(); // Could not get/create cache dir

        String timestamp = LocalDateTime.now().format(TIMESTAMP_FORMATTER);
        String filename = timestamp + RESPONSE_FILE_EXT;
        Path filePath = dir.resolve(filename);

        try {
            Files.writeString(filePath, content, StandardCharsets.UTF_8);
            System.out.println("Response saved to: " + filePath);
            return Optional.of(filePath);
        } catch (IOException e) {
            System.err.println("Error saving response to file: " + filePath);
            System.err.println("Error: " + e.getMessage());
            return Optional.empty();
        }
    }

    public void clearCacheFolder() {
        Path dir = getCacheDir();
        if (dir == null || !Files.isDirectory(dir)) {
            System.err.println("Cache directory not found or invalid: " + dir);
            return;
        }

        System.out.println("Clearing cache directory: " + dir);
        int count = 0;
        try (Stream<Path> files = Files.list(dir)) {
            List<Path> pathsToDelete = files
                .filter(Files::isRegularFile)
                .filter(p -> p.toString().endsWith(RESPONSE_FILE_EXT))
                .collect(Collectors.toList());

            for (Path file : pathsToDelete) {
                try {
                    Files.delete(file);
                    count++;
                } catch (IOException e) {
                    System.err.println("Error deleting file: " + file);
                    System.err.println("Error: " + e.getMessage());
                }
            }
        } catch (IOException e) {
            System.err.println("Error listing files in cache directory: " + dir);
            System.err.println("Error: " + e.getMessage());
            return;
        }
        System.out.println("Deleted " + count + " file(s) from cache.");
    }

    public Optional<Path> getLastResponseFile() {
        Path dir = getCacheDir();
        if (dir == null || !Files.isDirectory(dir)) return Optional.empty();

        try (Stream<Path> files = Files.list(dir)) {
            return files
                .filter(Files::isRegularFile)
                .filter(p -> p.toString().endsWith(RESPONSE_FILE_EXT))
                .max(Comparator.naturalOrder()); // Get the latest file based on timestamp filename
        } catch (IOException e) {
            System.err.println("Error finding last response file in: " + dir);
            System.err.println("Error: " + e.getMessage());
            return Optional.empty();
        }
    }

    public void printLastResponseContent() {
        Optional<Path> lastFile = getLastResponseFile();
        if (lastFile.isPresent()) {
            Path filePath = lastFile.get();
            try {
                String content = Files.readString(filePath, StandardCharsets.UTF_8);
                System.out.println("--- Last Response (" + filePath.getFileName() + ") ---");
                System.out.println(content);
                System.out.println("-----------------------------------");
            } catch (IOException e) {
                System.err.println("Error reading last response file: " + filePath);
                System.err.println("Error: " + e.getMessage());
            }
        } else {
            System.out.println("No response files found in cache: " + getCacheDir());
        }
    }
}