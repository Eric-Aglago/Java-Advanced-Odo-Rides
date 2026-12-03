package com.amalitech.odorides;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Finds trip log files and reads the trips in them. Each line is
 * {@code driverId,tripId,type,fare}.
 *
 * <p>Every reader is closed on every path, including when a line is bad. Anything it does
 * not recognise is rejected, never skipped, so no trip can silently drop out of a driver's
 * pay. Many worker threads share one instance, so the reader counters are atomic.
 */
public class TripLogReader implements SettlementJob.TripSource {

    private static final String LOG_FILE_PATTERN = "*.log";
    private static final String FIELD_SEPARATOR = ",";
    private static final int KEEP_EMPTY_FIELDS = -1;
    private static final int FIELD_COUNT = 4;
    private static final int DRIVER_FIELD = 0;
    private static final int TRIP_FIELD = 1;
    private static final int TYPE_FIELD = 2;
    private static final int FARE_FIELD = 3;

    private final AtomicInteger readersOpened = new AtomicInteger();
    private final AtomicInteger readersClosed = new AtomicInteger();

    /** Returns every trip log in the folder, sorted by file name. */
    public List<Path> listLogFiles(Path directory) throws IOException {
        List<Path> logFiles = new ArrayList<>();
        try (DirectoryStream<Path> entries =
                Files.newDirectoryStream(directory, LOG_FILE_PATTERN)) {
            entries.forEach(logFiles::add);
        }
        logFiles.sort(Path::compareTo);
        return logFiles;
    }

    @Override
    public List<Trip> readTrips(Path logFile) throws IOException {
        try (BufferedReader reader = open(logFile)) {
            List<Trip> trips = new ArrayList<>();
            int lineNumber = 0;
            String line;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                trips.add(parseLine(line, logFile.getFileName() + " line " + lineNumber));
            }
            return trips;
        }
    }

    public int readersOpened() {
        return readersOpened.get();
    }

    public int readersClosed() {
        return readersClosed.get();
    }

    private Trip parseLine(String line, String location) {
        try {
            return parse(line);
        } catch (IllegalArgumentException e) {
            throw new SettlementException(location + ": " + e.getMessage(), e);
        }
    }

    private Trip parse(String line) {
        String[] fields = line.split(FIELD_SEPARATOR, KEEP_EMPTY_FIELDS);
        if (fields.length != FIELD_COUNT) {
            throw new IllegalArgumentException(
                    "expected " + FIELD_COUNT + " fields but found " + fields.length);
        }
        String driverId = requireText(fields[DRIVER_FIELD], "driver id");
        String tripId = requireText(fields[TRIP_FIELD], "trip id");
        long fare = parseFare(fields[FARE_FIELD]);
        String type = fields[TYPE_FIELD];
        return switch (type) {
            case "STANDARD" -> new Trip.Standard(driverId, tripId, fare);
            case "POOL" -> new Trip.Pool(driverId, tripId, fare);
            default -> throw new IllegalArgumentException("unknown trip type \"" + type + "\"");
        };
    }

    private String requireText(String field, String fieldName) {
        if (field.isBlank()) {
            throw new IllegalArgumentException(fieldName + " is missing");
        }
        return field;
    }

    private long parseFare(String fareText) {
        long fare;
        try {
            fare = Long.parseLong(fareText);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("fare \"" + fareText + "\" is not a number", e);
        }
        if (fare < 0) {
            throw new IllegalArgumentException("fare " + fare + " is negative");
        }
        return fare;
    }

    private BufferedReader open(Path logFile) throws IOException {
        InputStreamReader fileReader =
                new InputStreamReader(Files.newInputStream(logFile), StandardCharsets.UTF_8);
        readersOpened.incrementAndGet();
        return new BufferedReader(fileReader) {
            @Override
            public void close() throws IOException {
                readersClosed.incrementAndGet();
                super.close();
            }
        };
    }
}
