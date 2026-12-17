package com.linkbreakers.examples.campaign;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/** Turns a {@link Campaign} into the plain-text report. No API calls here. */
final class Report {

    record Row(String label, int count) {}

    record LinkRow(String url, String name, int count) {}

    static final class Person {
        final String who;
        int visits;
        OffsetDateTime last;
        final TreeSet<String> links = new TreeSet<>();

        Person(String who) {
            this.who = who;
        }
    }

    private Report() {}

    static String render(Campaign c) {
        StringBuilder out = new StringBuilder();
        out.append(String.format("Campaign \"%s\": %d link%s, %s to %s (%d days)%n%n",
                c.tag, c.links.size(), c.links.size() == 1 ? "" : "s", c.from, c.to, c.days));
        if (c.total == 0) {
            out.append("No scans or clicks in this window yet.\n");
            return out.toString();
        }
        out.append(String.format("Scans and clicks  %d   first %s, last %s%n", c.total,
                c.firstAt.toLocalDate(), c.lastAt.toLocalDate()));
        out.append(String.format("Visitors          %d (one per phone or browser)%n", c.visitorIds.size()));

        out.append("\nBy day (days with none left out)    first visit  return visit  total\n");
        for (Map.Entry<LocalDate, int[]> d : c.byDay.entrySet()) {
            int[] n = d.getValue();
            out.append(String.format("  %s  %-20s %10d %13d %6d%n", d.getKey(), bar(n[0] + n[1], c), n[0], n[1], n[0] + n[1]));
        }

        out.append("\nBy country\n");
        appendRows(out, c.countries, c.total);
        out.append("\nBy device\n");
        appendRows(out, c.devices, c.total);

        out.append("\nBy link\n");
        List<LinkRow> links = new ArrayList<>(c.links);
        links.sort(Comparator.comparingInt(LinkRow::count).reversed());
        int width = links.stream().mapToInt(l -> l.url().length()).max().orElse(10);
        for (LinkRow l : links) {
            out.append(String.format("  %-" + width + "s %4d  %s%n", l.url(), l.count(), truncate(l.name(), 60)));
        }

        out.append(String.format("%nWho opened them (%d events read%s)%n", c.eventsRead,
                c.eventsCapped ? ", stopped at " + App.MAX_EVENTS : ""));
        for (Map.Entry<String, Integer> a : c.actors.entrySet()) {
            out.append(String.format("  %-14s %4d%n", actor(a.getKey()), a.getValue()));
        }

        out.append("\nIdentified visitors\n");
        if (c.identified.isEmpty()) {
            out.append("  none yet: a visitor is known once they fill a form step, a link is made for them\n"
                    + "  (`linkbreakers shorten --recipient`), or your code calls visitors:identify\n");
        }
        for (Person p : c.identified.values()) {
            out.append(String.format("  %-32s %-9s last %s  %s%n", p.who, p.visits + (p.visits == 1 ? " visit" : " visits"),
                    p.last.toLocalDate(), String.join(" ", p.links)));
        }
        return out.toString();
    }

    /** The name, email or phone a visitor is known by, or null when they are anonymous. */
    static String identity(String first, String last, String email, String phone) {
        String name = (blankToEmpty(first) + " " + blankToEmpty(last)).trim();
        String contact = !blankToEmpty(email).isEmpty() ? email : blankToEmpty(phone);
        if (name.isEmpty()) {
            return contact.isEmpty() ? null : contact;
        }
        return contact.isEmpty() ? name : name + " <" + contact + ">";
    }

    static String actor(String value) {
        return switch (value) {
            case "DEVICE_ACTOR_HUMAN" -> "people";
            case "DEVICE_ACTOR_BOT" -> "bots";
            case "DEVICE_ACTOR_AGENT" -> "AI agents";
            case "DEVICE_ACTOR_AUTOMATED" -> "automated";
            default -> "not classified";
        };
    }

    private static void appendRows(StringBuilder out, List<Row> rows, int total) {
        int width = rows.stream().mapToInt(r -> r.label().length()).max().orElse(10);
        for (Row r : rows) {
            out.append(String.format("  %-" + width + "s %5d  %3d%%%n", r.label(), r.count(),
                    Math.round(100.0 * r.count() / total)));
        }
    }

    private static String bar(int n, Campaign c) {
        int max = c.byDay.values().stream().mapToInt(v -> v[0] + v[1]).max().orElse(1);
        return "#".repeat(Math.max(1, Math.round(20f * n / max)));
    }

    private static String truncate(String s, int max) {
        s = blankToEmpty(s);
        return s.length() <= max ? s : s.substring(0, max - 1) + ".";
    }

    private static String blankToEmpty(String s) {
        return s == null ? "" : s.trim();
    }
}
