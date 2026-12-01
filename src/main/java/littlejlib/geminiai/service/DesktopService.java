package littlejlib.geminiai.service;

import java.awt.Desktop;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class DesktopService {

    public static void openPath(Path path) {
        if (path == null) {
            System.err.println("Error: Cannot open null path.");
            return;
        }

        if (!Desktop.isDesktopSupported()) {
            System.err.println("Error: Desktop operations not supported on this platform.");
            System.err.println("Path was: " + path);
            return;
        }

        Desktop desktop = Desktop.getDesktop();
        File fileToOpen = path.toFile();

        try {
            String action = Files.isDirectory(path) ? "directory" : "file";
            System.out.println("Opening " + action + ": " + path);
            desktop.open(fileToOpen);
        } catch (IOException e) {
            System.err.println("Error opening path: " + path);
            System.err.println("Error: " + e.getMessage());
        } catch (UnsupportedOperationException e) {
            System.err.println("Error: The 'open' operation might not be supported for this path type on this platform.");
            System.err.println("Error: " + e.getMessage());
        } catch (SecurityException e) {
             System.err.println("Error: Security restrictions prevent opening the path: " + path);
             System.err.println("Error: " + e.getMessage());
        } catch (IllegalArgumentException e) {
             System.err.println("Error: The specified path does not exist: " + path);
             System.err.println("Error: " + e.getMessage());
        }
    }
}