package com.amalitech.odorides;

/**
 * One completed trip from a day's trip log. Amounts are in pesewas.
 *
 * <p>The interface is sealed, so the set of trip types is closed. Code that handles trips
 * with a {@code switch} has no {@code default} branch, so adding a new trip type (for
 * example deliveries) fails to compile until every such place handles it.
 */
public sealed interface Trip permits Trip.Standard, Trip.Pool {

    int ONE_HUNDRED_PERCENT = 100;

    String driverId();

    String tripId();

    long fare();

    long driverEarnings();

    record Standard(String driverId, String tripId, long fare) implements Trip {

        public static final int DRIVER_SHARE_PERCENT = 80;

        @Override
        public long driverEarnings() {
            return shareOf(fare, DRIVER_SHARE_PERCENT);
        }
    }

    record Pool(String driverId, String tripId, long fare) implements Trip {

        public static final int DRIVER_SHARE_PERCENT = 70;

        @Override
        public long driverEarnings() {
            return shareOf(fare, DRIVER_SHARE_PERCENT);
        }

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
