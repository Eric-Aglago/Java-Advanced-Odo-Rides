import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

// Odo Rides: daily driver settlement.
// Reads the day's trip logs, split across many files, and totals what each driver
// earned, in pesewas. On a standard ride the driver keeps 80% of the fare; on a pool
// ride, where the fare is split between riders, the driver keeps 70%. It works most
// days. Run "stress" to see the trouble the finance team keeps hitting.
public class BatchTally {

    static final int FILES = 150;
    static final int RECORDS_PER_FILE = 60;
    static final Path DATA = Paths.get("data");

    // The day's tallies. Only the calling thread writes these, after every worker has
    // finished, so no two threads ever touch them at the same time.
    final Map<String, Long> totals = new HashMap<>();   // pesewas earned per driver
    long poolFares = 0;                                   // pool fares collected, for the pool report
    final Set<String> warnings = new HashSet<>();        // one settlement note per pool trip

    // What one file contributes. Each worker builds its own and shares nothing.
    record FileResult(Map<String, Long> totals, long poolFares, Set<String> warnings) {}

    // Counts every log reader opened and closed. The stress mode reports them.
    static final AtomicInteger READERS_OPENED = new AtomicInteger();
    static final AtomicInteger READERS_CLOSED = new AtomicInteger();

    public static void main(String[] args) throws Exception {
        String cmd = args.length > 0 ? args[0] : "run";
        switch (cmd) {
            case "generate" -> generate();
            case "stress" -> stress(args.length > 1 ? Integer.parseInt(args[1]) : 200,
                                    args.length > 2 ? Integer.parseInt(args[2]) : 16);
            default -> new BatchTally().runOnce();
        }
    }

    // Read one log file into a result of its own. Runs on a worker thread and touches no
    // shared state, so threads can't overwrite each other's numbers. If the file can't be
    // read, the error goes back to the caller instead of being printed and skipped.
    FileResult processFile(Path f) throws IOException {
        Map<String, Long> fileTotals = new HashMap<>();
        long filePoolFares = 0;
        Set<String> fileWarnings = new HashSet<>();
        // try-with-resources closes the reader on every path, including when a line fails.
        try (BufferedReader r = openLog(f)) {
            String line;
            int lineNumber = 0;
            while ((line = r.readLine()) != null) {
                lineNumber++;
                String where = f.getFileName() + " line " + lineNumber;
                // Keep empty fields (-1) so a missing value is caught, not silently dropped.
                String[] p = line.split(",", -1);
                if (p.length != 4) {
                    throw new IllegalArgumentException(where + ": expected 4 fields but found " + p.length);
                }
                String key = requireText(p[0], "driver id", where);
                String id = requireText(p[1], "trip id", where);
                String type = p[2];
                long value = parseFare(p[3], where);
                // Every trip type must be handled here. Anything else stops the job instead of
                // being skipped, so a new type (e.g. deliveries) can't silently go unpaid.
                switch (type) {
                    case "STANDARD" -> fileTotals.merge(key, value * 80 / 100, Long::sum);
                    case "POOL" -> {
                        fileTotals.merge(key, value * 70 / 100, Long::sum);
                        filePoolFares += value;
                        fileWarnings.add("Pool trip " + id + " for " + key + ": fare " + value + ", driver share 70%");
                    }
                    default -> throw new IllegalArgumentException(where + ": unknown trip type \"" + type + "\"");
                }
            }
        }
        return new FileResult(fileTotals, filePoolFares, fileWarnings);
    }

    static String requireText(String field, String name, String where) {
        if (field.isBlank()) throw new IllegalArgumentException(where + ": " + name + " is missing");
        return field;
    }

    static long parseFare(String text, String where) {
        long fare;
        try {
            fare = Long.parseLong(text);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(where + ": fare \"" + text + "\" is not a number", e);
        }
        if (fare < 0) throw new IllegalArgumentException(where + ": fare " + fare + " is negative");
        return fare;
    }

    long tally(int threads) throws Exception {
        totals.clear(); poolFares = 0; warnings.clear();
        List<Path> files = listData();
        List<Callable<FileResult>> tasks = new ArrayList<>();
        for (Path f : files) tasks.add(() -> processFile(f));
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Future<FileResult>> results;
        try {
            results = pool.invokeAll(tasks);   // waits until every file is done
        } finally {
            pool.shutdown();
        }
        // Merge on this thread only, after all workers have finished. invokeAll returns the
        // futures in the same order as the tasks, so results.get(i) belongs to files.get(i).
        // If any file failed, the whole settlement fails: a partial total is never returned.
        for (int i = 0; i < results.size(); i++) {
            FileResult fr;
            try {
                fr = results.get(i).get();
            } catch (ExecutionException e) {
                throw new IllegalStateException("Settlement failed, no earnings reported: could not settle "
                        + files.get(i).getFileName() + ": " + e.getCause(), e.getCause());
            }
            fr.totals().forEach((driver, earned) -> totals.merge(driver, earned, Long::sum));
            poolFares += fr.poolFares();
            warnings.addAll(fr.warnings());
        }
        long grand = 0;
        for (long v : totals.values()) grand += v;
        return grand;
    }

    void runOnce() throws Exception {
        long grand = tally(8);
        System.out.println("Earnings per driver (pesewas):");
        new TreeMap<>(totals).forEach((k, v) -> System.out.println("  " + k + ": " + v));
        System.out.println("Pool fares collected: " + poolFares + " (" + warnings.size() + " pool trips)");
        System.out.println("Total paid to drivers: " + grand);
    }

    static BufferedReader openLog(Path f) throws IOException {
        FileReader fileReader = new FileReader(f.toFile());   // count only readers that really opened
        READERS_OPENED.incrementAndGet();
        return new BufferedReader(fileReader) {
            @Override public void close() throws IOException {
                READERS_CLOSED.incrementAndGet();
                super.close();
            }
        };
    }

    static List<Path> listData() throws IOException {
        List<Path> out = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(DATA, "*.log")) {
            for (Path p : ds) out.add(p);
        }
        out.sort(Comparator.naturalOrder());
        return out;
    }

    // ---------------------------------------------------------------- generate
    static void generate() throws IOException {
        Files.createDirectories(DATA);
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(DATA, "*.log")) {
            for (Path p : ds) Files.delete(p);
        }
        Random rnd = new Random(42);
        long expectedGrand = 0, expectedScalar = 0;
        Set<String> expectedWarnings = new HashSet<>();
        for (int i = 0; i < FILES; i++) {
            StringBuilder sb = new StringBuilder();
            int hour = i % 15 + 6;
            for (int j = 0; j < RECORDS_PER_FILE; j++) {
                String driver = String.format("DRIVER_%02d", rnd.nextInt(12) + 1);
                String trip = String.format("T%03d-%02d", i + 1, j + 1);
                long fare = 1500 + rnd.nextInt(6000);
                if (rnd.nextInt(14) == 0) {
                    sb.append(driver).append(',').append(trip).append(",POOL,").append(fare).append('\n');
                    expectedGrand += fare * 70 / 100;
                    expectedScalar += fare;
                    expectedWarnings.add("Pool trip " + trip + " for " + driver + ": fare " + fare + ", driver share 70%");
                } else {
                    sb.append(driver).append(',').append(trip).append(",STANDARD,").append(fare).append('\n');
                    expectedGrand += fare * 80 / 100;
                }
            }
            Files.writeString(DATA.resolve(String.format("trips_%03d_h%02d.log", i + 1, hour)), sb.toString());
        }
        Files.writeString(DATA.resolve("EXPECTED.txt"),
                expectedGrand + "," + expectedScalar + "," + expectedWarnings.size() + "\n");
        System.out.println("Generated " + FILES + " files. Expected: grand total " + expectedGrand
                + ", pool fares " + expectedScalar + ", " + expectedWarnings.size() + " pool settlement notes.");
    }

    // ---------------------------------------------------------------- stress
    static void stress(int runs, int threads) throws Exception {
        String[] e = Files.readString(DATA.resolve("EXPECTED.txt")).trim().split(",");
        long expGrand = Long.parseLong(e[0]), expScalar = Long.parseLong(e[1]);
        int expWarnings = Integer.parseInt(e[2]);
        AtomicInteger crashedWorkers = new AtomicInteger();
        Thread.setDefaultUncaughtExceptionHandler((t, ex) -> crashedWorkers.incrementAndGet());
        READERS_OPENED.set(0);
        READERS_CLOSED.set(0);
        int wrong = 0, crashedRuns = 0, shown = 0;
        for (int i = 0; i < runs; i++) {
            int before = crashedWorkers.get();
            BatchTally job = new BatchTally();
            long grand;
            boolean failed = false;
            try {
                grand = job.tally(threads);
            } catch (IllegalStateException failure) {
                // A worker failed and the job refused to report. Count it, never hide it.
                grand = -1;
                failed = true;
                if (shown < 10) System.out.println("run " + i + ": " + failure.getMessage());
            }
            boolean crashed = failed || crashedWorkers.get() > before;
            boolean bad = failed || grand != expGrand || job.poolFares != expScalar || job.warnings.size() != expWarnings;
            if (crashed) crashedRuns++;
            if (bad) wrong++;
            if (failed) shown++;
            else if ((crashed || bad) && shown++ < 10) {
                System.out.println("run " + i + ": grand " + grand + " (expected " + expGrand + "), pool fares "
                        + job.poolFares + " (expected " + expScalar + "), pool settlement notes " + job.warnings.size()
                        + " (expected " + expWarnings + ")" + (crashed ? ", a worker thread crashed" : ""));
            }
        }
        System.out.println("--- " + runs + " runs on " + threads + " threads: " + wrong + " wrong, "
                + crashedRuns + " with a crashed worker, " + (runs - wrong) + " correct");
        System.out.println("--- log readers opened: " + READERS_OPENED.get() + ", closed: " + READERS_CLOSED.get());
    }
}
