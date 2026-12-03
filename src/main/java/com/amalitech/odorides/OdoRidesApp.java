package com.amalitech.odorides;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Odo Rides daily driver settlement.
 *
 * <p>Commands: {@code run} (default) settles the day and prints driver earnings;
 * {@code generate} rewrites the sample data; {@code stress [runs] [threads]} runs the
 * settlement many times and checks every result against the known correct answer.
 *
 * <p>If settlement fails, nothing is printed to standard output and the program ends with
 * a {@link SettlementException} that says why, so the exit code is non-zero. Invalid
 * command-line input ends with an {@link IllegalArgumentException} that shows the usage.
 */
public final class OdoRidesApp {

    private static final Path DATA_DIRECTORY = Path.of("data");
    private static final int SETTLEMENT_THREADS = 8;
    private static final int COMMAND_ARGUMENT = 0;
    private static final String USAGE = "usage: run | generate | stress [runs 1-"
            + StressOption.RUNS.maximum + "] [threads 1-" + StressOption.THREADS.maximum + "]";

    private final Path dataDirectory;
    private final PrintStream out;

    public OdoRidesApp(Path dataDirectory, PrintStream out) {
        this.dataDirectory = dataDirectory;
        this.out = out;
    }

    public static void main(String[] args) throws IOException, InterruptedException {
        new OdoRidesApp(DATA_DIRECTORY, System.out).execute(args);
    }

    public void execute(String[] args) throws IOException, InterruptedException {
        String command = args.length > COMMAND_ARGUMENT ? args[COMMAND_ARGUMENT] : "run";
        switch (command) {
            case "run" -> settleTheDay();
            case "generate" -> new SampleLogGenerator(dataDirectory, out).generate();
            case "stress" -> new StressHarness(dataDirectory, out).run(
                    StressOption.RUNS.readFrom(args), StressOption.THREADS.readFrom(args));
            default -> throw new IllegalArgumentException(
                    "unknown command \"" + command + "\". " + USAGE);
        }
    }

    private void settleTheDay() throws IOException, InterruptedException {
        TripLogReader tripLogReader = new TripLogReader();
        SettlementJob job = new SettlementJob(tripLogReader, SETTLEMENT_THREADS);
        try {
            job.settle(tripLogReader.listLogFiles(dataDirectory)).printReport(out);
        } catch (SettlementException e) {
            throw new SettlementException(
                    "Settlement failed, no earnings reported: " + e.getMessage(), e);
        }
    }

    /**
     * The optional numbers after {@code stress}, in the order they are typed. Each has a
     * safe range, so a typo can't start an unbounded number of threads or runs.
     */
    private enum StressOption {
        RUNS(200, 100_000),
        THREADS(16, 64);

        private static final int MINIMUM = 1;
        private static final int FIRST_OPTION_POSITION = 1;

        private final int defaultValue;
        private final int maximum;

        StressOption(int defaultValue, int maximum) {
            this.defaultValue = defaultValue;
            this.maximum = maximum;
        }

        int readFrom(String[] args) {
            int position = FIRST_OPTION_POSITION + ordinal();
            if (args.length <= position) {
                return defaultValue;
            }
            int value = parse(args[position]);
            if (value < MINIMUM || value > maximum) {
                throw new IllegalArgumentException(
                        label() + " must be between " + MINIMUM + " and " + maximum
                                + ", was " + value + ". " + USAGE);
            }
            return value;
        }

        private String label() {
            return name().toLowerCase(Locale.ROOT);
        }

        private int parse(String text) {
            try {
                return Integer.parseInt(text);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException(
                        label() + " must be a whole number, was \"" + text + "\". " + USAGE, e);
            }
        }
    }
}
