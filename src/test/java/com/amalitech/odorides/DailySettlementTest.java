package com.amalitech.odorides;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

class DailySettlementTest {

    @Test
    void printsTheReportInTheOriginalFormat() {
        TreeMap<String, Long> earnings = new TreeMap<>();
        earnings.put("DRIVER_02", 300L);
        earnings.put("DRIVER_01", 200L);
        DailySettlement settlement = new DailySettlement(earnings, 1000, Set.of("note"));
        ByteArrayOutputStream output = new ByteArrayOutputStream();

        settlement.printReport(TestFiles.printStreamFor(output));

        String expected = String.join(System.lineSeparator(),
                "Earnings per driver (pesewas):",
                "  DRIVER_01: 200",
                "  DRIVER_02: 300",
                "Pool fares collected: 1000 (1 pool trips)",
                "Total paid to drivers: 500",
                "");
        assertEquals(expected, output.toString(StandardCharsets.UTF_8));
    }
}
