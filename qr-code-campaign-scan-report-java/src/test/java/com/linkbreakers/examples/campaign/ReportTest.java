package com.linkbreakers.examples.campaign;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

class ReportTest {

    @Test
    void identityUsesNameAndContactWhenKnown() {
        assertEquals("Sam Ortiz <sam@example.com>", Report.identity("Sam", "Ortiz", "sam@example.com", null));
        assertEquals("+15550100", Report.identity(null, " ", "", "+15550100"));
        assertNull(Report.identity(null, null, null, null));
    }

    @Test
    void rendersEverySection() {
        TreeMap<LocalDate, int[]> byDay = new TreeMap<>();
        byDay.put(LocalDate.parse("2026-12-01"), new int[] {3, 1});
        Campaign c = new Campaign("spring-mailer", LocalDate.parse("2026-11-18"), LocalDate.parse("2026-12-16"), 29, 4,
                OffsetDateTime.parse("2026-12-01T09:00:00Z"), OffsetDateTime.parse("2026-12-01T18:00:00Z"), byDay,
                List.of(new Report.Row("FR  France", 4)), List.of(new Report.Row("mobile", 4)),
                List.of(new Report.LinkRow("https://linkbreak.ing/abc", "Mailer", 4),
                        new Report.LinkRow("https://linkbreak.ing/def", "Poster", 0)));
        c.eventsRead = 4;
        c.actors.put("DEVICE_ACTOR_HUMAN", 3);
        c.actors.put("DEVICE_ACTOR_AGENT", 1);
        Report.Person p = new Report.Person("sam@example.com");
        p.visits = 2;
        p.last = OffsetDateTime.parse("2026-12-01T18:00:00Z");
        p.links.add("abc");
        c.identified.put("v1", p);

        String out = Report.render(c);
        assertTrue(out.contains("Campaign \"spring-mailer\": 2 links"), out);
        assertTrue(out.contains("2026-12-01"), out);
        assertTrue(out.contains("FR  France"), out);
        assertTrue(out.contains("https://linkbreak.ing/def"), out);
        assertTrue(out.contains("AI agents"), out);
        assertTrue(out.contains("sam@example.com"), out);
    }
}
