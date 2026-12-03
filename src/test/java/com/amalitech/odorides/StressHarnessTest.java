package com.amalitech.odorides;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StressHarnessTest {

    @TempDir
    Path directory;

    @BeforeEach
    void generateSampleLogs() throws IOException {
        new SampleLogGenerator(directory, TestFiles.printStreamFor(new ByteArrayOutputStream()))
                .generate();
    }

    @Test
    void reportsEveryRunCorrectAndNoLeakedReaders() throws Exception {
        String report = stress(20, 16);
        assertTrue(report.contains("20 runs on 16 threads: 0 wrong, 0 with a crashed worker"),
                report);
        assertTrue(report.contains("log readers opened: 3000, closed: 3000"), report);
    }

    @Test
    void countsAFailedSettlementAsWrongAndCrashed() throws Exception {
        Files.writeString(directory.resolve("trips_999.log"), "D1,T1,DELIVERY,1000\n");
        String report = stress(3, 4);
        assertTrue(report.contains("3 wrong, 3 with a crashed worker, 0 correct"), report);
        assertTrue(report.contains("run 0: settlement failed: Could not settle trips_999.log"),
                report);
    }

    @Test
    void countsAWrongTotalAndShowsOnlyTheFirstTenProblems() throws Exception {
        writeExpected("1,2916834,662");
        String report = stress(12, 4);
        assertTrue(report.contains("12 wrong, 0 with a crashed worker, 0 correct"), report);
        assertTrue(report.contains("run 9: grand 31961066 (expected 1)"), report);
        assertFalse(report.contains("run 10:"), report);
    }

    @Test
    void countsWrongPoolFares() throws Exception {
        writeExpected("31961066,1,662");
        assertTrue(stress(1, 2).contains("1 wrong"));
    }

    @Test
    void countsWrongPoolNoteCount() throws Exception {
        writeExpected("31961066,2916834,1");
        assertTrue(stress(1, 2).contains("1 wrong"));
    }

    @Test
    void rejectsZeroRuns() {
        assertThrows(IllegalArgumentException.class, () -> stress(0, 4));
    }

    private void writeExpected(String line) throws IOException {
        Files.writeString(directory.resolve(SampleLogGenerator.EXPECTED_FILE), line + "\n");
    }

    private String stress(int runs, int threads) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        new StressHarness(directory, TestFiles.printStreamFor(output)).run(runs, threads);
        return output.toString(StandardCharsets.UTF_8);
    }
}
