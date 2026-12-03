package com.amalitech.odorides;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Small helpers shared by the tests. */
final class TestFiles {

    private TestFiles() {
    }

    static Path writeLog(Path directory, String fileName, String... lines) throws IOException {
        return Files.writeString(directory.resolve(fileName), String.join("\n", lines) + "\n");
    }

    static PrintStream printStreamFor(ByteArrayOutputStream output) {
        return new PrintStream(output, true, StandardCharsets.UTF_8);
    }
}
