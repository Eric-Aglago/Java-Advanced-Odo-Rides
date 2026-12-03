package com.amalitech.odorides;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TripLogReaderTest {

    @TempDir
    Path directory;

    private final TripLogReader reader = new TripLogReader();

    @Test
    void readsStandardAndPoolTripsInOrder() throws IOException {
        Path logFile = TestFiles.writeLog(directory, "trips.log",
                "DRIVER_03,T1,STANDARD,4263", "DRIVER_12,T2,POOL,6741");
        assertEquals(List.of(new Trip.Standard("DRIVER_03", "T1", 4263),
                new Trip.Pool("DRIVER_12", "T2", 6741)), reader.readTrips(logFile));
    }

    @Test
    void closesTheReaderAfterReading() throws IOException {
        reader.readTrips(TestFiles.writeLog(directory, "trips.log", "D1,T1,STANDARD,1000"));
        assertAll(
                () -> assertEquals(1, reader.readersOpened()),
                () -> assertEquals(1, reader.readersClosed()));
    }

    @Test
    void closesTheReaderEvenWhenALineIsBad() throws IOException {
        Path logFile = TestFiles.writeLog(directory, "trips.log", "D1,T1,STANDARD,oops");
        assertThrows(SettlementException.class, () -> reader.readTrips(logFile));
        assertEquals(reader.readersOpened(), reader.readersClosed());
    }

    @Test
    void rejectsUnknownTripTypeNamingTheFileAndLine() throws IOException {
        Path logFile = TestFiles.writeLog(directory, "trips_007.log",
                "D1,T1,STANDARD,1000", "D1,T2,DELIVERY,1000");
        SettlementException error =
                assertThrows(SettlementException.class, () -> reader.readTrips(logFile));
        assertEquals("trips_007.log line 2: unknown trip type \"DELIVERY\"", error.getMessage());
    }

    @Test
    void rejectsLineWithMissingField() throws IOException {
        assertBadLine("D1,T1,1000");
    }

    @Test
    void rejectsLineWithExtraField() throws IOException {
        assertBadLine("D1,T1,STANDARD,1000,extra");
    }

    @Test
    void rejectsFareThatIsNotANumber() throws IOException {
        assertBadLine("D1,T1,STANDARD,12abc");
    }

    @Test
    void rejectsNegativeFare() throws IOException {
        assertBadLine("D1,T1,STANDARD,-5");
    }

    @Test
    void rejectsMissingDriverId() throws IOException {
        assertBadLine(",T1,STANDARD,1000");
    }

    @Test
    void rejectsMissingTripId() throws IOException {
        assertBadLine("D1,,STANDARD,1000");
    }

    @Test
    void rejectsBlankLine() throws IOException {
        assertBadLine("");
    }

    @Test
    void listsOnlyLogFilesSortedByName() throws IOException {
        Path second = TestFiles.writeLog(directory, "trips_002.log", "x");
        Path first = TestFiles.writeLog(directory, "trips_001.log", "x");
        TestFiles.writeLog(directory, "EXPECTED.txt", "x");
        assertEquals(List.of(first, second), reader.listLogFiles(directory));
    }

    private void assertBadLine(String line) throws IOException {
        Path logFile = TestFiles.writeLog(directory, "bad.log", line);
        SettlementException error =
                assertThrows(SettlementException.class, () -> reader.readTrips(logFile));
        assertTrue(error.getMessage().startsWith("bad.log line 1:"), error.getMessage());
    }
}
