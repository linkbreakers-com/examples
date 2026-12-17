package com.linkbreakers.examples.campaign;

import com.linkbreakers.ApiClient;
import com.linkbreakers.ApiException;
import com.linkbreakers.api.AnalyticsApi;
import com.linkbreakers.api.EventsApi;
import com.linkbreakers.api.LinksApi;
import com.linkbreakers.api.TagsApi;
import com.linkbreakers.auth.HttpBearerAuth;
import com.linkbreakers.model.ApiTag;
import com.linkbreakers.model.BreakdownDataPoint;
import com.linkbreakers.model.DeviceDataPoint;
import com.linkbreakers.model.Event;
import com.linkbreakers.model.EventsMetric;
import com.linkbreakers.model.GetBreakdownRequest;
import com.linkbreakers.model.GetDeviceDistributionRequest;
import com.linkbreakers.model.GetGroupedTimeSeriesRequest;
import com.linkbreakers.model.GetTopLinksRequest;
import com.linkbreakers.model.GroupByDimension;
import com.linkbreakers.model.Link;
import com.linkbreakers.model.ListEventsJsonResponse;
import com.linkbreakers.model.ListLinksResponse;
import com.linkbreakers.model.TimeSeriesPoint;
import com.linkbreakers.model.TimeSeriesSeries;
import com.linkbreakers.model.TopLinkDataPoint;
import com.linkbreakers.model.Visitor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * "How did this campaign do?" A campaign is a tag: every link and QR code carrying it.
 *
 * <pre>
 * mvn -q compile exec:java -Dexec.args="spring-mailer"
 * mvn -q compile exec:java -Dexec.args="spring-mailer --days 30"
 * </pre>
 */
public class App {

    static final int MAX_EVENTS = 10_000;

    public static void main(String[] args) throws IOException {
        String tag = null;
        int days = 90;
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("--days") && i + 1 < args.length) {
                days = Integer.parseInt(args[++i]);
            } else if (!args[i].startsWith("--") && tag == null) {
                tag = args[i];
            } else {
                usage();
            }
        }
        if (tag == null || days < 1) {
            usage();
        }

        Map<String, String> env = loadEnv(Path.of(".env"));
        try {
            Campaign campaign = read(client(env), tag, days);
            System.out.print(Report.render(campaign));
        } catch (ApiException e) {
            System.err.println("Linkbreakers API error " + e.getCode() + ": " + e.getResponseBody());
            System.exit(1);
        } catch (IllegalStateException e) {
            System.err.println(e.getMessage());
            System.exit(1);
        }
    }

    static Campaign read(ApiClient client, String tagName, int days) throws ApiException {
        // Whole UTC days, today included: from midnight `days - 1` days ago to midnight tonight.
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        OffsetDateTime start = today.minusDays(days - 1L).atStartOfDay().atOffset(ZoneOffset.UTC);
        OffsetDateTime end = today.plusDays(1).atStartOfDay().atOffset(ZoneOffset.UTC);

        String tagId = tagId(new TagsApi(client), tagName);
        List<Link> links = links(new LinksApi(client), tagName);

        AnalyticsApi analytics = new AnalyticsApi(client);
        EventsMetric totals = analytics.analyticsServiceGetEventsMetric(start, end, null, null, tagId, null);

        // Every analytics read takes the same filter: tagId selects every link carrying the tag.
        TreeMap<LocalDate, int[]> byDay = new TreeMap<>();
        var series = analytics.analyticsServiceGetGroupedTimeSeries(new GetGroupedTimeSeriesRequest()
                .tagId(tagId).startDate(start).endDate(end)
                .groupBy(GroupByDimension.GROUP_BY_DIMENSION_VISIT_TYPE)
                .intervalInMinutes(24 * 60), null);
        for (TimeSeriesSeries s : nonNull(series.getSeries())) {
            int column = "RETURNING".equals(s.getLabel()) ? 1 : 0;
            for (TimeSeriesPoint p : nonNull(s.getPoints())) {
                if (p.getValue() != null && p.getValue() > 0) {
                    // A point is labelled by the END of the interval it counts: 2026-11-05T00:00Z holds November 4.
                    LocalDate day = p.getTimestamp().atZoneSameInstant(ZoneOffset.UTC).toLocalDate().minusDays(1);
                    byDay.computeIfAbsent(day, d -> new int[2])[column] += p.getValue();
                }
            }
        }

        List<Report.Row> countries = new ArrayList<>();
        for (BreakdownDataPoint p : nonNull(analytics.analyticsServiceGetBreakdown(new GetBreakdownRequest()
                .dimension("country").tagId(tagId).startDate(start).endDate(end).limit(250), null).getData())) {
            countries.add(new Report.Row(p.getCode() + "  " + p.getLabel(), p.getEventCount()));
        }

        List<Report.Row> devices = new ArrayList<>();
        for (DeviceDataPoint p : nonNull(analytics.analyticsServiceGetDeviceDistribution(new GetDeviceDistributionRequest()
                .tagId(tagId).startDate(start).endDate(end), null).getData())) {
            devices.add(new Report.Row(p.getDeviceType().toLowerCase(), p.getEventCount()));
        }

        // Top links answers shortlink, name and count; links with no scans are not in it.
        Map<String, Integer> perLink = new HashMap<>();
        for (TopLinkDataPoint p : nonNull(analytics.analyticsServiceGetTopLinks(new GetTopLinksRequest()
                .tagId(tagId).startDate(start).endDate(end).limit(Math.max(links.size(), 1)), null).getData())) {
            perLink.put(p.getShortlink(), p.getEventCount());
        }
        List<Report.LinkRow> linkRows = new ArrayList<>();
        for (Link l : links) {
            linkRows.add(new Report.LinkRow(l.getEntrypoint(), l.getName(), perLink.getOrDefault(l.getShortlink(), 0)));
        }

        Campaign campaign = new Campaign(tagName, start.toLocalDate(), today, days,
                orZero(totals.getTotalEvents()), totals.getFirstAt(), totals.getLastAt(),
                byDay, countries, devices, linkRows);
        readEvents(new EventsApi(client), tagId, start, end, campaign);
        return campaign;
    }

    /** The raw events: who opened the links (people, bots, AI agents) and which visitors are known by name. */
    static void readEvents(EventsApi events, String tagId, OffsetDateTime start, OffsetDateTime end, Campaign c)
            throws ApiException {
        String page = null;
        do {
            // 500 per page: above it the API answers 50 (its default), although it documents 1000 as the max.
            ListEventsJsonResponse response = events.eventsServiceList(null, start, end, null, 500L, page,
                    List.of("visitor", "device", "link"), null, null, tagId, null, null).getJson();
            if (response == null) {
                break;
            }
            for (Event e : nonNull(response.getEvents())) {
                c.eventsRead++;
                String actor = e.getDevice() == null || e.getDevice().getDeviceActor() == null
                        ? "DEVICE_ACTOR_UNKNOWN" : e.getDevice().getDeviceActor().getValue();
                c.actors.merge(actor, 1, Integer::sum);
                if (e.getVisitorId() != null) {
                    c.visitorIds.add(e.getVisitorId());
                }
                Visitor v = e.getVisitor();
                String who = v == null ? null : Report.identity(v.getFirstName(), v.getLastName(), v.getEmail(), v.getPhone());
                if (who != null) {
                    Report.Person p = c.identified.computeIfAbsent(v.getId(), id -> new Report.Person(who));
                    p.visits++;
                    if (e.getLink() != null) {
                        p.links.add(e.getLink().getShortlink());
                    }
                    if (p.last == null || e.getCreatedAt().isAfter(p.last)) {
                        p.last = e.getCreatedAt();
                    }
                }
            }
            page = Boolean.TRUE.equals(response.getHasMore()) ? response.getNextPageToken() : null;
        } while (page != null && c.eventsRead < MAX_EVENTS);
        c.eventsCapped = page != null;
    }

    static String tagId(TagsApi tags, String name) throws ApiException {
        // search matches partial names, so keep the exact one.
        for (ApiTag t : nonNull(tags.tagsServiceList(100L, name, null, null).getTags())) {
            if (name.equals(t.getName())) {
                return t.getId();
            }
        }
        throw new IllegalStateException("No tag named \"" + name + "\" in this workspace. "
                + "A campaign here is a tag: put it on the links with the dashboard, the API or "
                + "`linkbreakers shorten --campaign " + name + "`.");
    }

    static List<Link> links(LinksApi api, String tagName) throws ApiException {
        List<Link> all = new ArrayList<>();
        String page = null;
        do {
            ListLinksResponse r = api.linksServiceList(100L, page, null, List.of(tagName),
                    null, "LINK_SORT_FIELD_CREATED_AT", "SORT_DIRECTION_ASC", null, null, null);
            all.addAll(nonNull(r.getLinks()));
            page = r.getNextPageToken() == null || r.getNextPageToken().isEmpty() ? null : r.getNextPageToken();
        } while (page != null);
        return all;
    }

    static ApiClient client(Map<String, String> env) {
        String token = env.get("LINKBREAKERS_TOKEN");
        if (token == null || token.isBlank()) {
            throw new IllegalStateException("LINKBREAKERS_TOKEN is not set: copy .env.example to .env and add your workspace token");
        }
        ApiClient client = new ApiClient();
        client.setBasePath(env.getOrDefault("LINKBREAKERS_API_URL", "https://api.linkbreakers.com"));
        client.setReadTimeout(60_000);
        ((HttpBearerAuth) client.getAuthentication("bearerAuth")).setBearerToken(token);
        return client;
    }

    /** The environment, with KEY=value lines from .env filling what it does not set. */
    static Map<String, String> loadEnv(Path file) throws IOException {
        Map<String, String> env = new LinkedHashMap<>();
        if (Files.exists(file)) {
            for (String line : Files.readAllLines(file)) {
                line = line.trim();
                int eq = line.indexOf('=');
                if (line.isEmpty() || line.startsWith("#") || eq < 1) {
                    continue;
                }
                String value = line.substring(eq + 1).trim();
                if (!value.isEmpty()) {
                    env.put(line.substring(0, eq).trim(), value);
                }
            }
        }
        env.putAll(System.getenv());
        return env;
    }

    private static void usage() {
        System.err.println("Usage: <campaign tag> [--days 90]");
        System.exit(2);
    }

    private static int orZero(Integer n) {
        return n == null ? 0 : n;
    }

    private static <T> List<T> nonNull(List<T> list) {
        return list == null ? List.of() : list;
    }
}
