package com.amalitech.odorides;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

/**
 * Runs the settlement many times on many threads and compares every result with
 * {@code EXPECTED.txt}. It reports the same three things as the original harness (wrong
 * runs, runs where a worker failed, log readers opened against closed) and also the
 * average run time, to show the fixes did not make the job slow.
 *
 * <p>A worker can no longer crash unseen: its failure comes back to the job and stops the
 * settlement. So a run "with a crashed worker" is now a run where settlement failed.
 */
public class StressHarness {

    private final Path dataDirectory;
    private final PrintStream out;

    public StressHarness(Path dataDirectory, PrintStream out) {
        this.dataDirectory = dataDirectory;
        this.out = out;
    }

    public void run(int runs, int threadCount) throws IOException, InterruptedException {
        if (runs < 1) {
            throw new IllegalArgumentException("runs must be at least 1, was " + runs);
        }
        TripLogReader tripLogReader = new TripLogReader();
        SettlementJob job = new SettlementJob(tripLogReader, threadCount);
        Tally tally = new Tally(Expected.readFrom(dataDirectory), out);
        long startNanos = System.nanoTime();
        for (int runIndex = 0; runIndex < runs; runIndex++) {
            try {
                tally.recordResult(runIndex, job.settle(tripLogReader.listLogFiles(dataDirectory)));
            } catch (SettlementException e) {
                tally.recordFailure(runIndex, e);
            }
        }
        long averageMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos) / runs;
        out.println(tally.summary(runs, threadCount));
        out.println("--- log readers opened: " + tripLogReader.readersOpened()
                + ", closed: " + tripLogReader.readersClosed());
        out.println("--- average time per run: " + averageMillis + " ms");
    }

    /** Counts wrong and failed runs, and prints the first few so they can be looked at. */
    private static final class Tally {

        private static final int MAX_FAILURES_SHOWN = 10;

        private final Expected expected;
        private final PrintStream out;
        private int wrongRuns;
        private int failedRuns;
        private int failuresShown;

        Tally(Expected expected, PrintStream out) {
            this.expected = expected;
            this.out = out;
        }

        void recordResult(int runIndex, DailySettlement settlement) {
            if (!expected.matches(settlement)) {
                wrongRuns++;
                show("run " + runIndex + ": " + expected.compareWith(settlement));
            }
        }

        void recordFailure(int runIndex, SettlementException failure) {
            wrongRuns++;
            failedRuns++;
            show("run " + runIndex + ": settlement failed: " + failure.getMessage());
        }

        String summary(int runs, int threadCount) {
            return "--- " + runs + " runs on " + threadCount + " threads: " + wrongRuns
                    + " wrong, " + failedRuns + " with a crashed worker, "
                    + (runs - wrongRuns) + " correct";
        }

        private void show(String description) {
            if (failuresShown < MAX_FAILURES_SHOWN) {
                out.println(description);
                failuresShown++;
            }
        }
    }

    /** The known correct answer, as written to {@code EXPECTED.txt} by the generator. */
    private record Expected(long totalPaid, long poolFares, int poolNotes) {

        private static final int TOTAL_PAID_POSITION = 0;
        private static final int POOL_FARES_POSITION = 1;
        private static final int POOL_NOTES_POSITION = 2;

        static Expected readFrom(Path dataDirectory) throws IOException {
            Path expectedFile = dataDirectory.resolve(SampleLogGenerator.EXPECTED_FILE);
            String[] values = Files.readString(expectedFile).trim().split(",");
            return new Expected(
                    Long.parseLong(values[TOTAL_PAID_POSITION]),
                    Long.parseLong(values[POOL_FARES_POSITION]),
                    Integer.parseInt(values[POOL_NOTES_POSITION]));
        }

        boolean matches(DailySettlement settlement) {
            return settlement.totalPaidToDrivers() == totalPaid
                    && settlement.poolFares() == poolFares
                    && settlement.poolTripCount() == poolNotes;
        }

        String compareWith(DailySettlement settlement) {
            return "grand " + settlement.totalPaidToDrivers() + " (expected " + totalPaid + ")"
                    + ", pool fares " + settlement.poolFares() + " (expected " + poolFares + ")"
                    + ", pool settlement notes " + settlement.poolTripCount()
                    + " (expected " + poolNotes + ")";
        }
    }
}
