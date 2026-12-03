package com.amalitech.odorides;

import java.io.PrintStream;
import java.util.Collections;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * The day's settlement once every file has been read and merged.
 *
 * @param earningsByDriver pesewas earned per driver, sorted by driver id
 * @param poolFares total pool fares collected, in pesewas
 * @param poolNotes one distinct settlement note per pool trip
 */
public record DailySettlement(
        SortedMap<String, Long> earningsByDriver,
        long poolFares,
        Set<String> poolNotes) {

    public DailySettlement {
        earningsByDriver = Collections.unmodifiableSortedMap(new TreeMap<>(earningsByDriver));
        poolNotes = Set.copyOf(poolNotes);
    }

    public long totalPaidToDrivers() {
        return earningsByDriver.values().stream().mapToLong(Long::longValue).sum();
    }

    public int poolTripCount() {
        return poolNotes.size();
    }

    /** Prints the settlement in the format finance already uses. */
    public void printReport(PrintStream out) {
        out.println("Earnings per driver (pesewas):");
        earningsByDriver.forEach(
                (driverId, earnings) -> out.println("  " + driverId + ": " + earnings));
        out.println("Pool fares collected: " + poolFares + " (" + poolTripCount() + " pool trips)");
        out.println("Total paid to drivers: " + totalPaidToDrivers());
    }
}
