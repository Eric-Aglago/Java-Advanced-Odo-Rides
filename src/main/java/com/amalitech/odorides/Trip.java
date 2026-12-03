package com.amalitech.odorides;

/**
 * One completed trip from a day's trip log. Amounts are in pesewas.
 *
 * <p>The interface is sealed, so the set of trip types is closed. Code that handles trips
 * with a {@code switch} has no {@code default} branch, so adding a new trip type (for
 * example deliveries) fails to compile until every such place handles it.
 */
public sealed interface Trip permits Trip.Standard, Trip.Pool {

    /** Shares are whole percentages of the fare. */
    int ONE_HUNDRED_PERCENT = 100;

    String driverId();

    String tripId();

    long fare();

    long driverEarnings();

    /** A standard ride: one rider, and the driver keeps 80% of the fare. */
    record Standard(String driverId, String tripId, long fare) implements Trip {

        public static final int DRIVER_SHARE_PERCENT = 80;

        @Override
        public long driverEarnings() {
            return shareOf(fare, DRIVER_SHARE_PERCENT);
        }
    }

    /** A pool ride: the fare is split between riders, and the driver keeps 70% of it. */
    record Pool(String driverId, String tripId, long fare) implements Trip {

        public static final int DRIVER_SHARE_PERCENT = 70;

        @Override
        public long driverEarnings() {
            return shareOf(fare, DRIVER_SHARE_PERCENT);
        }

        /** The line that goes into the pool report for this trip. */
        public String settlementNote() {
            return "Pool trip " + tripId + " for " + driverId + ": fare " + fare
                    + ", driver share " + DRIVER_SHARE_PERCENT + "%";
        }
    }

    // Rounded down to the whole pesewa on each trip, as Odo has always settled drivers.
    private static long shareOf(long fare, int percent) {
        return fare * percent / ONE_HUNDRED_PERCENT;
    }
}
