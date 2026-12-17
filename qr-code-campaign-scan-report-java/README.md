# How did this campaign do? A QR code campaign scan report (Java)

Give it a campaign name and it prints every scan and click of the campaign's QR codes and links: by day, by country, by device, per link, whether people, bots or AI agents opened them, and which visitors are known by name or email. One read-only Java program on the official [Linkbreakers](https://linkbreakers.com/developers?utm_source=github&utm_content=qr-code-campaign-scan-report-java) Java SDK, for a weekly report, a cron job, or a coding agent asked "how did the campaign do?".

```text
Campaign "winter-test-drives": 3 links, 2026-11-18 to 2026-12-17 (30 days)

Scans and clicks  6   first 2026-12-17, last 2026-12-17
Visitors          5 (one per phone or browser)
...
Identified visitors
  priya.raman@example.com          1 visit   last 2026-12-17  HkvC94TZp
  sam.ortiz@example.com            2 visits  last 2026-12-17  sNNC9fHZp
```

The last block is the part a scan counter cannot give you: a link made for one person (`linkbreakers shorten --recipient`) or a form step on the code tells you who opened it, not just how many.

A campaign here is a **tag**: every link and QR code carrying it. `linkbreakers shorten --campaign <name>` and the dashboard both set it; so does `tags` in the API when a link is created.

## Quickstart

You need Java 17+, Maven, and a Linkbreakers workspace API token with the `links:read` and `analytics:read` scopes ([create one here](https://app.linkbreakers.com/workspace/dashboard/api-tokens); [what tokens and scopes are](https://linkbreakers.com/help/article/what-are-api-tokens?utm_source=github&utm_content=qr-code-campaign-scan-report-java)). The program only reads: it creates, changes and deletes nothing.

```bash
git clone https://github.com/linkbreakers-com/examples.git
cd examples/qr-code-campaign-scan-report-java

cp .env.example .env          # then paste your token after LINKBREAKERS_TOKEN=
mvn -q compile exec:java -Dexec.args="spring-mailer"
mvn -q compile exec:java -Dexec.args="spring-mailer --days 30"
```

- `<campaign tag>`: the exact tag name. A name that matches no tag stops with a message saying so.
- `--days 90`: how many whole days back, today included (UTC). Default 90.

`mvn test` checks the report's formatting, with no token and no network.

## Sample output

Two real runs against the production API on 2026-12-17, in our examples workspace.

**A campaign with identified visitors.** For this run we made a campaign, `winter-test-drives`, with the CLI: one link for a poster (no recipient) and one link each for two made-up people, `sam.ortiz@example.com` and `priya.raman@example.com`, all pointing at the same page. Then six test visits from one computer, each a plain request with a phone or desktop browser's user agent and no cookies: three to the poster link (two as QR code scans, one as a click), two to Sam's link, one to Priya's. That computer's IP address geolocates to Mexico, hence `MX`. The three links were deleted after the run.

```text
$ mvn -q compile exec:java -Dexec.args="winter-test-drives --days 30"
Campaign "winter-test-drives": 3 links, 2026-11-18 to 2026-12-17 (30 days)

Scans and clicks  6   first 2026-12-17, last 2026-12-17
Visitors          5 (one per phone or browser)

By day (days with none left out)    first visit  return visit  total
  2026-12-17  ####################          6             0      6

By country
  MX  Mexico     6  100%

By device
  mobile      5   83%
  desktop     1   17%

By link
  https://linkbreak.ing/KEAC9fHZp    3  en.wikipedia.org/wiki/Test_drive
  https://linkbreak.ing/sNNC9fHZp    2  en.wikipedia.org/wiki/Test_drive for sam.ortiz@example.com
  https://linkbreak.ing/HkvC94TZp    1  en.wikipedia.org/wiki/Test_drive for priya.raman@example.com

Who opened them (6 events read)
  people            6

Identified visitors
  priya.raman@example.com          1 visit   last 2026-12-17  HkvC94TZp
  sam.ortiz@example.com            2 visits  last 2026-12-17  sNNC9fHZp
```

Six visits, five visitors: Sam's two visits are one person, because the link was made for him. The three poster visits stay anonymous. Every visit counts as a first visit because each request came without the cookie a returning browser sends.

**A campaign over several days.** `csv-import` is the tag of the codes made by the [bulk QR codes from a CSV](../bulk-dynamic-qr-codes-from-csv-python) examples, and its scans are the test scans made when those examples were run (from Amsterdam, hence `NL`). Nobody was identified on them, and the report says so:

```text
$ mvn -q compile exec:java -Dexec.args="csv-import"
Campaign "csv-import": 13 links, 2026-09-19 to 2026-12-17 (90 days)

Scans and clicks  21   first 2026-10-27, last 2026-11-06
Visitors          21 (one per phone or browser)

By day (days with none left out)    first visit  return visit  total
  2026-10-27  ######                        4             0      4
  2026-11-04  ####################         13             0     13
  2026-11-06  ######                        4             0      4

By country
  NL  Netherlands    21  100%

By device
  mobile     18   86%
  unknown     3   14%

By link
  https://linkbreak.ing/nLPFAKycp    3  Lunch menu
  https://linkbreak.ing/sirfUKmnM    3  Museum visit
  https://linkbreak.ing/PMVw9HynM    2  QR code on Wikipedia
  https://linkbreak.ing/byP3Adycp    2  Conference schedule
  https://linkbreak.ing/Un94UKynM    2  Dinner menu
  https://linkbreak.ing/m6_49QynM    2  Dinner menu
  https://linkbreak.ing/QpVwrTmnM    1  Python home page
  https://linkbreak.ing/xHV6rHynM    1  OpenStreetMap
  https://linkbreak.ing/pkgFAdynM    1  Cookie recipe
  https://linkbreak.ing/pyPFAdmnp    1  Store locator
  https://linkbreak.ing/fx94Idycp    1  Store locator
  https://linkbreak.ing/uy_491mnp    1  Store locator
  https://linkbreak.ing/DowfrQmcM    1  Cookie recipe

Who opened them (21 events read)
  people           21

Identified visitors
  none yet: a visitor is known once they fill a form step, a link is made for them
  (`linkbreakers shorten --recipient`), or your code calls visitors:identify
```

On a real campaign the "Who opened them" block is rarely all people: on one of our own links, 11 visits in a year were 9 people, 1 bot and 1 AI agent. They all count in the totals above it, like in the dashboard; [how Linkbreakers tells them apart](https://linkbreakers.com/help/article/how-linkbreakers-detects-ai-agents-and-automated-browsers?utm_source=github&utm_content=qr-code-campaign-scan-report-java).

## How it works

`App.java` reads, `Report.java` prints. Eight SDK calls, all reads:

1. **`TagsApi.tagsServiceList(100L, name, null, null)`** turns the campaign name into the tag id. `search` matches partial names, so the code keeps the exact one.
2. **`LinksApi.linksServiceList(..., List.of(name), ...)`** lists the campaign's links. This filter takes tag names; the analytics reads below take the tag id.
3. **`AnalyticsApi`**, each with `tagId(...)`, `startDate(...)` and `endDate(...)`:
   - `analyticsServiceGetEventsMetric`: the total, first and last scan
   - `analyticsServiceGetGroupedTimeSeries` with `groupBy(GROUP_BY_DIMENSION_VISIT_TYPE)` and `intervalInMinutes(1440)`: scans per day, first visits and return visits apart
   - `analyticsServiceGetBreakdown` with `dimension("country")`: per country (`city`, `browser`, `platform` and `inAppBrowser` work the same way)
   - `analyticsServiceGetDeviceDistribution`: per device type
   - `analyticsServiceGetTopLinks`: per link. Links nobody opened are not in its answer; the code adds them from step 2 with 0.
4. **`EventsApi.eventsServiceList`** with `include` `visitor`, `device` and `link`, 500 events a page: who opened the links (`device.deviceActor`: human, bot, AI agent) and which visitors have a name, email or phone.

The same country read in REST:

```bash
curl -s https://api.linkbreakers.com/v1/analytics/breakdown \
  -H "Authorization: Bearer $LINKBREAKERS_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"dimension": "country", "tagId": "<tag id>",
       "startDate": "2026-11-18T00:00:00Z", "endDate": "2026-12-18T00:00:00Z"}'
```

## Ask your coding agent

Claude Code, Codex or any agent with a shell can answer "how did the `spring-mailer` campaign do?" without this program, with the Linkbreakers CLI (it reads `LINKBREAKERS_TOKEN`):

```bash
npx -y linkbreakers-cli tags list --page-size 100 --search spring-mailer -o json      # the tag id
npx -y linkbreakers-cli analytics get-top-links --tag-id <tag id> \
  --start-date 2026-11-18T00:00:00Z --end-date 2026-12-18T00:00:00Z -o json         # per link
npx -y linkbreakers-cli analytics get-breakdown --dimension country --tag-id <tag id> \
  --start-date 2026-11-18T00:00:00Z --end-date 2026-12-18T00:00:00Z -o json         # per country
npx -y linkbreakers-cli events list --tag-id <tag id> --include visitor --page-size 500 -o json   # who
```

`analytics get-device-distribution`, `get-grouped-time-series` and `get-events-metric` take the same `--tag-id`. Or ask it to run this program: `AGENTS.md` has the command.

Over MCP, connect the hosted server (`claude mcp add --transport http linkbreakers https://mcp.linkbreakers.com` in Claude Code; [other clients](https://linkbreakers.com/help/article/mcp-server-setup?utm_source=github&utm_content=qr-code-campaign-scan-report-java)). There the agent finds the tag with `tags_list` and reads the campaign's visits with `events_list`, filtered by the tag id.

## Good to know

- **A time series point is labelled by the end of the interval it counts.** With daily intervals, the point `2026-11-05T00:00:00Z` holds the scans of November 4. The code shifts each point back one day, and ends the window at midnight tonight so today has its own point. Read the time series yourself and you will be one day late without this.
- **Ask for 500 events a page, not more.** The API documents 1,000 as the maximum, but above 500 it answered 50 (its default) on 2026-12-17. The code pages through either way.
- **Days are UTC.** A scan at 23:30 in New York counts on the next day.
- **Visitors are per phone or browser,** until they are identified: one person on two phones is two visitors, unless a link made for them or a form joins them.
- **Plan limits on raw events:** on the Free plan the events list goes back 2 weeks, on Light 3 months, so the "Who opened them" and "Identified visitors" blocks cover that much at most.
- **One filter at a time.** The analytics reads take at most one of `linkId`, `directoryId` and `tagId`; `countries` combines with any of them. To compare two campaigns, run the program twice.

## Related

- Scans per product line and per country, from tags: [qr-code-scans-by-product-and-country-python](../qr-code-scans-by-product-and-country-python)
- Every scan as it happens, in Slack, also in Java: [qr-code-scans-to-slack-webhook-java](../qr-code-scans-to-slack-webhook-java)
- Links made per person, so their clicks identify them: [sms-links-per-recipient-typescript](../sms-links-per-recipient-typescript), [email-links-per-recipient-python](../email-links-per-recipient-python), [shorten-links-in-a-message-rust](../shorten-links-in-a-message-rust)
- Guides: [how to use tags to segment QR campaigns](https://linkbreakers.com/help/article/how-to-use-tags-to-segment-and-analyze-qr-campaigns?utm_source=github&utm_content=qr-code-campaign-scan-report-java), [Java SDK quickstart](https://linkbreakers.com/help/article/java-sdk-quickstart?utm_source=github&utm_content=qr-code-campaign-scan-report-java), [CLI setup](https://linkbreakers.com/help/article/linkbreakers-cli-setup?utm_source=github&utm_content=qr-code-campaign-scan-report-java), [all developer docs](https://linkbreakers.com/developers?utm_source=github&utm_content=qr-code-campaign-scan-report-java)

## License

MIT, see [LICENSE](../LICENSE).
