package com.linkbreakers.examples.campaign;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** What the report prints: analytics totals for the window, plus what the raw events add. */
class Campaign {
    final String tag;
    final LocalDate from;
    final LocalDate to;
    final int days;
    final int total;
    final OffsetDateTime firstAt;
    final OffsetDateTime lastAt;
    /** Day to {first visits, return visits}; days with none are left out. */
    final TreeMap<LocalDate, int[]> byDay;
    final List<Report.Row> countries;
    final List<Report.Row> devices;
    final List<Report.LinkRow> links;

    int eventsRead;
    boolean eventsCapped;
    final Map<String, Integer> actors = new LinkedHashMap<>();
    final Set<String> visitorIds = new HashSet<>();
    final Map<String, Report.Person> identified = new LinkedHashMap<>();

    Campaign(String tag, LocalDate from, LocalDate to, int days, int total, OffsetDateTime firstAt,
             OffsetDateTime lastAt, TreeMap<LocalDate, int[]> byDay, List<Report.Row> countries,
             List<Report.Row> devices, List<Report.LinkRow> links) {
        this.tag = tag;
        this.from = from;
        this.to = to;
        this.days = days;
        this.total = total;
        this.firstAt = firstAt;
        this.lastAt = lastAt;
        this.byDay = byDay;
        this.countries = countries;
        this.devices = devices;
        this.links = links;
    }
}
