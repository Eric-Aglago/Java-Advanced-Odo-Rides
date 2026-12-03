package com.amalitech.odorides;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;

/**
 * Settles a day's trip logs, reading the files in parallel.
 *
 * <p>Each worker settles one file and returns its own result. Nothing is shared between
 * workers. The results are merged on the calling thread only after every worker has
 * finished, so the totals are the same on any number of threads. If any file fails, or a
 * trip appears twice, the whole settlement fails and nothing is reported.
 */
public class SettlementJob {

    private final TripSource tripSource;
    private final int threadCount;

    public SettlementJob(TripSource tripSource, int threadCount) {
        if (threadCount < 1) {
            throw new IllegalArgumentException(
                    "threadCount must be at least 1, was " + threadCount);
        }
        this.tripSource = tripSource;
        this.threadCount = threadCount;
    }

    /**
     * Settles every log file.
     *
     * @throws SettlementException if any file can't be settled or a trip appears twice
     * @throws InterruptedException if the calling thread is interrupted while waiting
     */
    public DailySettlement settle(List<Path> logFiles) throws InterruptedException {
        List<FileSettlement> fileSettlements = settleInParallel(logFiles);
        rejectDuplicateTrips(fileSettlements);
        return merge(fileSettlements);
    }

    private List<FileSettlement> settleInParallel(List<Path> logFiles)
            throws InterruptedException {
        List<Callable<FileSettlement>> tasks = logFiles.stream()
                .<Callable<FileSettlement>>map(logFile -> () -> settleFile(logFile))
                .toList();
        try (ExecutorService executor = Executors.newFixedThreadPool(threadCount)) {
            return collectResults(logFiles, executor.invokeAll(tasks));
        }
    }

    // Runs on a worker thread. It only reads its own file and builds a new result.
    private FileSettlement settleFile(Path logFile) throws IOException {
        List<Trip> trips = tripSource.readTrips(logFile);
        List<Trip.Pool> poolTrips = trips.stream()
                .flatMap(trip -> asPoolTrip(trip).stream())
                .toList();
        return new FileSettlement(
                logFile,
                trips.stream().collect(Collectors.groupingBy(
                        Trip::driverId, Collectors.summingLong(Trip::driverEarnings))),
                poolTrips.stream().mapToLong(Trip.Pool::fare).sum(),
                poolTrips.stream().map(Trip.Pool::settlementNote).collect(Collectors.toSet()),
                trips.stream().map(Trip::tripId).toList());
    }

    /**
     * Decides which trips belong in the pool report. There is deliberately no default
     * branch: a new trip type will not compile until someone decides how it is reported.
     */
    private Optional<Trip.Pool> asPoolTrip(Trip trip) {
        return switch (trip) {
            case Trip.Standard standard -> Optional.empty();
            case Trip.Pool pool -> Optional.of(pool);
        };
    }

    // invokeAll returns the futures in task order, so futures.get(i) is logFiles.get(i).
    private List<FileSettlement> collectResults(List<Path> logFiles,
            List<Future<FileSettlement>> futures) throws InterruptedException {
        List<FileSettlement> results = new ArrayList<>();
        for (int i = 0; i < futures.size(); i++) {
            results.add(resultOf(logFiles.get(i), futures.get(i)));
        }
        return results;
    }

    private FileSettlement resultOf(Path logFile, Future<FileSettlement> future)
            throws InterruptedException {
        try {
            return future.get();
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            throw new SettlementException(
                    "Could not settle " + logFile.getFileName() + ": " + cause.getMessage(), cause);
        }
    }

    /**
     * Every trip has a unique id, so seeing one twice means a log was copied or uploaded
     * again. Without this check those trips would be paid twice.
     */
    private void rejectDuplicateTrips(List<FileSettlement> fileSettlements) {
        Map<String, Path> fileByTripId = new HashMap<>();
        for (FileSettlement fileSettlement : fileSettlements) {
            for (String tripId : fileSettlement.tripIds()) {
                Path firstFile = fileByTripId.putIfAbsent(tripId, fileSettlement.logFile());
                if (firstFile != null) {
                    throw new SettlementException("Trip " + tripId + " appears more than once ("
                            + firstFile.getFileName() + " and "
                            + fileSettlement.logFile().getFileName()
                            + "). Settlement stopped so no driver is paid twice for one trip.");
                }
            }
        }
    }

    private DailySettlement merge(List<FileSettlement> fileSettlements) {
        SortedMap<String, Long> earningsByDriver = fileSettlements.stream()
                .flatMap(fileSettlement -> fileSettlement.earningsByDriver().entrySet().stream())
                .collect(Collectors.groupingBy(
                        Map.Entry::getKey,
                        TreeMap::new,
                        Collectors.summingLong(Map.Entry::getValue)));
        long poolFares = fileSettlements.stream().mapToLong(FileSettlement::poolFares).sum();
        Set<String> poolNotes = fileSettlements.stream()
                .flatMap(fileSettlement -> fileSettlement.poolNotes().stream())
                .collect(Collectors.toSet());
        return new DailySettlement(earningsByDriver, poolFares, poolNotes);
    }

    /**
     * Where the job gets each file's trips from. The job defines what it needs and the
     * reader provides it, so the job never depends on how files are actually read.
     * Implementations are called from many threads at once and must be thread-safe.
     */
    @FunctionalInterface
    public interface TripSource {

        List<Trip> readTrips(Path logFile) throws IOException;
    }

    /** What one log file contributes. Immutable, so it is safe to hand between threads. */
    private record FileSettlement(
            Path logFile,
            Map<String, Long> earningsByDriver,
            long poolFares,
            Set<String> poolNotes,
            List<String> tripIds) {

        FileSettlement {
            earningsByDriver = Map.copyOf(earningsByDriver);
            poolNotes = Set.copyOf(poolNotes);
            tripIds = List.copyOf(tripIds);
        }
    }
}
