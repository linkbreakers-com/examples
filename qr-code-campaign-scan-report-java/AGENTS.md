# AGENTS.md

- Java 17+ and Maven. Dependencies download on the first build.
- Env (from `.env` or the environment, never committed): `LINKBREAKERS_TOKEN` (scopes `links:read`, `analytics:read`). Read-only: the report creates nothing.
- Run: `mvn -q compile exec:java -Dexec.args="<campaign tag> [--days 90]"`. A campaign is a tag on links (`linkbreakers shorten --campaign <name>` sets it).
- Test: `mvn test` (formatting only, no token, no network).
- SDK calls (`com.linkbreakers:linkbreakers-sdk` 1.207.0): `TagsApi.tagsServiceList`, `LinksApi.linksServiceList` (tags filter takes names), `AnalyticsApi.analyticsServiceGetEventsMetric`, `analyticsServiceGetGroupedTimeSeries`, `analyticsServiceGetBreakdown`, `analyticsServiceGetDeviceDistribution`, `analyticsServiceGetTopLinks` (these take the tag id), `EventsApi.eventsServiceList` with `include` visitor, device, link.
- A time series point is labelled by the end of the interval it counts; the code shifts it back one day.
