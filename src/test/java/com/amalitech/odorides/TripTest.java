package com.amalitech.odorides;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class TripTest {

    @Test
    void standardTripPaysDriverEightyPercent() {
        assertEquals(4000, new Trip.Standard("DRIVER_01", "T1", 5000).driverEarnings());
    }

    @Test
    void standardTripRoundsDownToWholePesewa() {
        assertEquals(1599, new Trip.Standard("DRIVER_01", "T1", 1999).driverEarnings());
    }

    @Test
    void poolTripPaysDriverSeventyPercent() {
        assertEquals(3500, new Trip.Pool("DRIVER_01", "T1", 5000).driverEarnings());
    }

    @Test
    void poolTripRoundsDownToWholePesewa() {
        assertEquals(1399, new Trip.Pool("DRIVER_01", "T1", 1999).driverEarnings());
    }

    @Test
    void poolTripNoteKeepsTheReportWording() {
        assertEquals("Pool trip T001-09 for DRIVER_12: fare 6741, driver share 70%",
                new Trip.Pool("DRIVER_12", "T001-09", 6741).settlementNote());
    }
}
