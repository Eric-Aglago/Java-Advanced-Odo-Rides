package com.amalitech.odorides;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

/**
 * Writes the sample trip logs and {@code EXPECTED.txt}, the known correct answer, as
 * {@code totalPaidToDrivers,poolFares,poolNoteCount}.
 *
 * <p>The expected totals are worked out here with their own arithmetic, on purpose, rather
 * than by calling the settlement code. If they shared code, a bug in the pay rules would
 * also change the "correct" answer and the stress harness could never catch it.
 */
public class SampleLogGenerator {

    public static final String EXPECTED_FILE = "EXPECTED.txt";

    private static final int FILE_COUNT = 150;
    private static final int TRIPS_PER_FILE = 60;
    private static final long RANDOM_SEED = 42;
    private static final int DRIVER_COUNT = 12;
    private static final int MINIMUM_FARE = 1500;
    private static final int FARE_RANGE = 6000;
    private static final int ONE_IN_N_TRIPS_IS_POOL = 14;
    private static final int FIRST_HOUR = 6;
    private static final int HOURS_PER_DAY = 15;

    private final Path dataDirectory;
    private final PrintStream out;
    private final TripLogReader tripLogReader = new TripLogReader();
    private final Random random = new Random(RANDOM_SEED);
    private ExpectedTotals expected = new ExpectedTotals();

    public SampleLogGenerator(Path dataDirectory, PrintStream out) {
        this.dataDirectory = dataDirectory;
        this.out = out;
    }

    public void generate() throws IOException {
        random.setSeed(RANDOM_SEED);
        expected = new ExpectedTotals();
        prepareDirectory();
        for (int fileIndex = 0; fileIndex < FILE_COUNT; fileIndex++) {
            writeLogFile(fileIndex);
        }
        Files.writeString(dataDirectory.resolve(EXPECTED_FILE), expected.asFileLine());
        out.println("Generated " + FILE_COUNT + " files. Expected: " + expected.describe());
    }

    private void prepareDirectory() throws IOException {
        Files.createDirectories(dataDirectory);
        for (Path oldLog : tripLogReader.listLogFiles(dataDirectory)) {
            Files.delete(oldLog);
        }
    }

    private void writeLogFile(int fileIndex) throws IOException {
        StringBuilder lines = new StringBuilder();
        for (int tripIndex = 0; tripIndex < TRIPS_PER_FILE; tripIndex++) {
            lines.append(nextTripLine(fileIndex, tripIndex)).append('\n');
        }
        int hour = fileIndex % HOURS_PER_DAY + FIRST_HOUR;
        String fileName = String.format("trips_%03d_h%02d.log", fileIndex + 1, hour);
        Files.writeString(dataDirectory.resolve(fileName), lines.toString());
    }

    // The random calls must stay in this order, or the sample data changes.
    private String nextTripLine(int fileIndex, int tripIndex) {
        String driverId = String.format("DRIVER_%02d", random.nextInt(DRIVER_COUNT) + 1);
        String tripId = String.format("T%03d-%02d", fileIndex + 1, tripIndex + 1);
        long fare = MINIMUM_FARE + random.nextInt(FARE_RANGE);
        if (random.nextInt(ONE_IN_N_TRIPS_IS_POOL) == 0) {
            expected.addPoolTrip(driverId, tripId, fare);
            return driverId + "," + tripId + ",POOL," + fare;
        }
        expected.addStandardTrip(fare);
        return driverId + "," + tripId + ",STANDARD," + fare;
    }

    /** Keeps the expected answer while the sample logs are being written. */
    private static final class ExpectedTotals {

        private static final int STANDARD_SHARE_PERCENT = 80;
        private static final int POOL_SHARE_PERCENT = 70;
        private static final int ONE_HUNDRED_PERCENT = 100;

        private final Set<String> poolNotes = new HashSet<>();
        private long totalPaid;
        private long poolFares;

        void addStandardTrip(long fare) {
            totalPaid += fare * STANDARD_SHARE_PERCENT / ONE_HUNDRED_PERCENT;
        }

        void addPoolTrip(String driverId, String tripId, long fare) {
            totalPaid += fare * POOL_SHARE_PERCENT / ONE_HUNDRED_PERCENT;
            poolFares += fare;
            poolNotes.add("Pool trip " + tripId + " for " + driverId + ": fare " + fare
                    + ", driver share " + POOL_SHARE_PERCENT + "%");
        }

        String asFileLine() {
            return totalPaid + "," + poolFares + "," + poolNotes.size() + "\n";
        }

        String describe() {
            return "grand total " + totalPaid + ", pool fares " + poolFares + ", "
                    + poolNotes.size() + " pool settlement notes.";
        }
    }
}
