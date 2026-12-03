package com.amalitech.odorides;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class OdoRidesAppTest {

    private static final String LAST_REPORT_LINE = "Total paid to drivers: 31961066";

    @TempDir
    Path directory;

    private final ByteArrayOutputStream output = new ByteArrayOutputStream();
    private OdoRidesApp app;

    @BeforeEach
    void createApp() {
        app = new OdoRidesApp(directory, TestFiles.printStreamFor(output));
    }

    @Test
    void generateWritesTheSampleLogs() throws Exception {
        app.execute(new String[] {"generate"});
        assertTrue(Files.exists(directory.resolve(SampleLogGenerator.EXPECTED_FILE)));
    }

    @Test
    void runPrintsTheCorrectSettlement() throws Exception {
        app.execute(new String[] {"generate"});
        app.execute(new String[] {"run"});
        assertTrue(printed().contains(LAST_REPORT_LINE), printed());
    }

    @Test
    void runIsTheDefaultCommand() throws Exception {
        app.execute(new String[] {"generate"});
        app.execute(new String[] {});
        assertTrue(printed().contains(LAST_REPORT_LINE), printed());
    }

    @Test
    void runFailsLoudlyAndPrintsNothingWhenATripIsDuplicated() throws Exception {
        app.execute(new String[] {"generate"});
        Files.copy(directory.resolve("trips_001_h06.log"), directory.resolve("trips_copy.log"));
        output.reset();
        SettlementException error = assertThrows(SettlementException.class,
                () -> app.execute(new String[] {"run"}));
        assertTrue(error.getMessage().startsWith("Settlement failed, no earnings reported: Trip"),
                error.getMessage());
        assertEquals("", printed());
    }

    @Test
    void stressUsesTheGivenRunsAndThreads() throws Exception {
        app.execute(new String[] {"generate"});
        app.execute(new String[] {"stress", "3", "2"});
        assertTrue(printed().contains("3 runs on 2 threads: 0 wrong"), printed());
    }

    @Test
    void stressDefaultsTo200RunsOn16Threads() throws Exception {
        writeTinySampleData();
        app.execute(new String[] {"stress"});
        assertTrue(printed().contains("200 runs on 16 threads: 0 wrong"), printed());
    }

    @Test
    void stressDefaultsThreadsWhenOnlyRunsAreGiven() throws Exception {
        writeTinySampleData();
        app.execute(new String[] {"stress", "2"});
        assertTrue(printed().contains("2 runs on 16 threads: 0 wrong"), printed());
    }

    @Test
    void rejectsAnUnknownCommandInsteadOfRunningSettlement() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> app.execute(new String[] {"stres"}));
        assertTrue(error.getMessage().startsWith("unknown command \"stres\". usage:"),
                error.getMessage());
    }

    @Test
    void rejectsRunsThatAreNotANumber() {
        assertRejected("runs must be a whole number", "stress", "abc");
    }

    @Test
    void rejectsZeroRuns() {
        assertRejected("runs must be between 1 and 100000", "stress", "0");
    }

    @Test
    void rejectsTooManyRuns() {
        assertRejected("runs must be between 1 and 100000", "stress", "100001");
    }

    @Test
    void rejectsZeroThreads() {
        assertRejected("threads must be between 1 and 64", "stress", "5", "0");
    }

    @Test
    void rejectsTooManyThreadsSoATypoCantStartAMillionThreads() {
        assertRejected("threads must be between 1 and 64", "stress", "5", "1000000");
    }

    @Test
    void mainSettlesTheSampleDataInTheProjectFolder() throws IOException, InterruptedException {
        PrintStream originalOut = System.out;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        System.setOut(TestFiles.printStreamFor(captured));
        try {
            OdoRidesApp.main(new String[] {"run"});
        } finally {
            System.setOut(originalOut);
        }
        assertTrue(captured.toString(StandardCharsets.UTF_8).contains(LAST_REPORT_LINE));
    }

    private void assertRejected(String expectedStart, String... args) {
        IllegalArgumentException error =
                assertThrows(IllegalArgumentException.class, () -> app.execute(args));
        assertTrue(error.getMessage().startsWith(expectedStart), error.getMessage());
    }

    // One trip and its known answer: keeps the 200-run default test fast.
    private void writeTinySampleData() throws IOException {
        TestFiles.writeLog(directory, "trips_001.log", "D1,T1,STANDARD,1000");
        Files.writeString(directory.resolve(SampleLogGenerator.EXPECTED_FILE), "800,0,0\n");
    }

    private String printed() {
        return output.toString(StandardCharsets.UTF_8);
    }
}
