package androidsamples.java.ManageExpenses.testing;

import static org.junit.Assert.assertTrue;

import androidx.annotation.NonNull;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** The code of the app, for tests that check a rule for all of it. */
public final class SourceCode {
    private SourceCode() {}

    /** All its files, from every folder. */
    @NonNull
    public static List<File> files() throws IOException {
        try (Stream<Path> paths =
                 Files.walk(Paths.get("src/main/java/androidsamples/java/ManageExpenses"))) {
            List<File> files = paths.filter(path -> path.toString().endsWith(".java")).sorted()
                .map(Path::toFile).collect(Collectors.toList());
            assertTrue("only " + files.size() + " files", files.size() > 300);
            return files;
        }
    }
}
