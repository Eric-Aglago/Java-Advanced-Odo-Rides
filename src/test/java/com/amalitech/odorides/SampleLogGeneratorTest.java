package com.amalitech.odorides;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SampleLogGeneratorTest {

    @TempDir
    Path directory;

    @Test
    void producesTheSameSampleDataAsTheOriginalProgram() throws IOException {
        String report = generate();
        assertEquals("31961066,2916834,662",
                Files.readString(directory.resolve(SampleLogGenerator.EXPECTED_FILE)).trim());
        assertTrue(report.contains("Generated 150 files. Expected: grand total 31961066"), report);
    }

    @Test
    void replacesOldLogsWhenRunAgain() throws IOException {
        Files.writeString(directory.resolve("old.log"), "x");
        generate();
        generate();
        assertEquals(150, new TripLogReader().listLogFiles(directory).size());
        assertEquals("31961066,2916834,662",
                Files.readString(directory.resolve(SampleLogGenerator.EXPECTED_FILE)).trim());
    }

    private String generate() throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        new SampleLogGenerator(directory, TestFiles.printStreamFor(output)).generate();
        return output.toString(StandardCharsets.UTF_8);
    }
}
