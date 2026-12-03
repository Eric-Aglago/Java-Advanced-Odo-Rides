package com.amalitech.odorides;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SettlementJobTest {

    private static final int FILE_COUNT = 40;
    private static final int REPEATS = 50;
    private static final int THREADS = 16;

    @TempDir
    Path directory;

    private final TripLogReader reader = new TripLogReader();
    private final SettlementJob job = new SettlementJob(reader, THREADS);

    @Test
    void givesTheSameExactTotalsEveryTimeOnManyThreads() throws Exception {
        List<Path> logFiles = writeFilesWhereEveryDriverIsInEveryFile();
        for (int repeat = 0; repeat < REPEATS; repeat++) {
            DailySettlement settlement = job.settle(logFiles);
            assertAll(
                    () -> assertEquals(Map.of("D1", FILE_COUNT * 800L, "D2", FILE_COUNT * 700L),
                            settlement.earningsByDriver()),
                    () -> assertEquals(FILE_COUNT * 1000L, settlement.poolFares()),
                    () -> assertEquals(FILE_COUNT, settlement.poolTripCount()));
        }
        assertEquals(reader.readersOpened(), reader.readersClosed());
    }

    @Test
    void mergesFilesAndSortsDriversForTheReport() throws Exception {
        Path first = TestFiles.writeLog(directory, "a.log", "D2,T1,STANDARD,1000");
        Path second = TestFiles.writeLog(directory, "b.log",
                "D1,T2,POOL,1000", "D2,T3,POOL,500");
        DailySettlement settlement = job.settle(List.of(first, second));
        assertAll(
                () -> assertEquals(List.of("D1", "D2"),
                        List.copyOf(settlement.earningsByDriver().keySet())),
                () -> assertEquals(Long.valueOf(800 + 350),
                        settlement.earningsByDriver().get("D2")),
                () -> assertEquals(1500, settlement.poolFares()),
                () -> assertEquals(2, settlement.poolTripCount()));
    }

    @Test
    void worksWithAnyTripSourceNotJustFiles() throws Exception {
        SettlementJob.TripSource fakeSource =
                logFile -> List.of(new Trip.Standard("D1", logFile.toString(), 1000));
        DailySettlement settlement =
                new SettlementJob(fakeSource, THREADS).settle(List.of(Path.of("x"), Path.of("y")));
        assertEquals(1600, settlement.totalPaidToDrivers());
    }

    @Test
    void failsTheWholeSettlementWhenOneFileHasABadLine() throws IOException {
        Path good = TestFiles.writeLog(directory, "a.log", "D1,T1,STANDARD,1000");
        Path bad = TestFiles.writeLog(directory, "b.log", "D1,T2,STANDARD,oops");
        SettlementException error =
                assertThrows(SettlementException.class, () -> job.settle(List.of(good, bad)));
        assertTrue(error.getMessage().startsWith("Could not settle b.log"), error.getMessage());
    }

    @Test
    void failsTheWholeSettlementWhenAFileCannotBeRead() throws IOException {
        Path good = TestFiles.writeLog(directory, "a.log", "D1,T1,STANDARD,1000");
        Path unreadable = Files.createDirectory(directory.resolve("b.log"));
        SettlementException error = assertThrows(SettlementException.class,
                () -> job.settle(List.of(good, unreadable)));
        assertTrue(error.getMessage().startsWith("Could not settle b.log"), error.getMessage());
    }

    @Test
    void refusesToPayAReUploadedFileTwice() throws IOException {
        Path original = TestFiles.writeLog(directory, "a.log", "D1,T1,STANDARD,1000");
        Path copy = Files.copy(original, directory.resolve("a_copy.log"));
        SettlementException error = assertThrows(SettlementException.class,
                () -> job.settle(List.of(original, copy)));
        assertTrue(error.getMessage().startsWith(
                "Trip T1 appears more than once (a.log and a_copy.log)"), error.getMessage());
    }

    @Test
    void refusesATripRepeatedInsideOneFile() throws IOException {
        Path logFile = TestFiles.writeLog(directory, "a.log",
                "D1,T1,STANDARD,1000", "D1,T1,STANDARD,1000");
        assertThrows(SettlementException.class, () -> job.settle(List.of(logFile)));
    }

    @Test
    void rejectsZeroThreads() {
        assertThrows(IllegalArgumentException.class, () -> new SettlementJob(reader, 0));
    }

    private List<Path> writeFilesWhereEveryDriverIsInEveryFile() throws IOException {
        List<Path> logFiles = new ArrayList<>();
        for (int file = 0; file < FILE_COUNT; file++) {
            logFiles.add(TestFiles.writeLog(directory, "trips_" + file + ".log",
                    "D1,S" + file + ",STANDARD,1000",
                    "D2,P" + file + ",POOL,1000"));
        }
        return logFiles;
    }
}
