# Linkbreakers examples

How do you create, change and track dynamic QR codes from code? These are small, working examples for the [Linkbreakers](https://linkbreakers.com/developers?utm_source=github&utm_content=examples-index) QR code API, its SDKs (TypeScript, Python, Go, Java, Rust) and MCP server: bulk QR codes from a CSV, changing a printed code's destination, scan tracking by product and country, a campaign scan report, scans to Slack through a signed webhook, device routing, A/B tests, and replacing every link in a message with a tracked short link per recipient. Each directory is one task, self-contained, with its own README, dependencies, `.env.example` and `AGENTS.md`. Every example is run against the live API before it is published.

## Examples by task

| Task | Language | Directory |
|---|---|---|
| A/B test a QR code: a traffic split sends half the scans to page A and half to page B, keeps a returning visitor on the same page, then reads visitors per page and ends the test | Rust | [`ab-test-qr-code-traffic-split-rust`](ab-test-qr-code-traffic-split-rust) |
| One QR code for an app download: App Store on iPhone, Google Play on Android, a web page on everything else | Python | [`app-download-qr-code-iphone-android-python`](app-download-qr-code-iphone-android-python) |
| Change where a printed QR code goes: update the redirect step behind a dynamic QR code, then check the short link serves the new page | Go | [`change-qr-code-destination-after-printing-go`](change-qr-code-destination-after-printing-go) |
| Bulk-create dynamic QR codes and short links from a CSV, then export scan counts to a CSV | Python | [`bulk-dynamic-qr-codes-from-csv-python`](bulk-dynamic-qr-codes-from-csv-python) |
| Bulk-create dynamic QR codes and short links from a CSV, then export scan counts to a CSV | TypeScript | [`bulk-dynamic-qr-codes-from-csv-typescript`](bulk-dynamic-qr-codes-from-csv-typescript) |
| Bulk-create dynamic QR codes and short links from a CSV, then export scan counts to a CSV | Go | [`bulk-dynamic-qr-codes-from-csv-go`](bulk-dynamic-qr-codes-from-csv-go) |
| QR code scans by product line and by country: tag each code with its product line, then read scans filtered by tag and country | Python | [`qr-code-scans-by-product-and-country-python`](qr-code-scans-by-product-and-country-python) |
| How did this campaign do? A scan report for every QR code and link carrying a campaign tag: by day, country, device and link, people vs bots vs AI agents, and the visitors known by name or email | Java | [`qr-code-campaign-scan-report-java`](qr-code-campaign-scan-report-java) |
| QR code scans to Slack in real time: a webhook receiver that verifies Linkbreakers' signature and posts each scan to a Slack channel | Java | [`qr-code-scans-to-slack-webhook-java`](qr-code-scans-to-slack-webhook-java) |
| Retargeting pixels on every QR code and short link: set a Meta Pixel, Google tag, TikTok Pixel, LinkedIn Insight Tag or GTM container once, check which fire on a code | Python | [`retargeting-pixels-on-every-qr-code-python`](retargeting-pixels-on-every-qr-code-python) |
| Replace every link in an SMS with a tracked short link per recipient: one call per message, a click identifies the person by phone number | TypeScript | [`sms-links-per-recipient-typescript`](sms-links-per-recipient-typescript) |
| Replace every link in an HTML email with a tracked short link per recipient, in the `href`s and in the text, one `.eml` per person | Python | [`email-links-per-recipient-python`](email-links-per-recipient-python) |
| Shorten every link in a message from the command line: pipe in an SMS, email or notification, get it back with tracked short links, punctuation kept | Rust | [`shorten-links-in-a-message-rust`](shorten-links-in-a-message-rust) |

The three message examples call `POST /v1/links/shorten-text`. The guide: [Replace every link in a message with a tracked short link](https://linkbreakers.com/help/article/replace-every-link-in-a-message-with-a-tracked-short-link?utm_source=github&utm_content=examples-index). For coding agents, the skill [`shorten-links-in-messages`](https://github.com/linkbreakers-com/agent-skills/tree/main/skills/shorten-links-in-messages) in `linkbreakers-com/agent-skills`.

## Run one

```bash
git clone https://github.com/linkbreakers-com/examples.git
cd examples/<directory>
```

Then follow that directory's README. You need a workspace API token: [create one](https://app.linkbreakers.com/workspace/dashboard/api-tokens), and read [what tokens and scopes are](https://linkbreakers.com/help/article/what-are-api-tokens?utm_source=github&utm_content=examples-index).

## SDKs and tools

[TypeScript](https://github.com/linkbreakers-com/linkbreakers-typescript) · [Python](https://github.com/linkbreakers-com/linkbreakers-python) · [Go](https://github.com/linkbreakers-com/linkbreakers-go) · [Java](https://github.com/linkbreakers-com/linkbreakers-java) · [Rust](https://github.com/linkbreakers-com/linkbreakers-rust) · [CLI](https://github.com/linkbreakers-com/linkbreakers-cli) · [MCP server](https://github.com/linkbreakers-com/linkbreakers-mcp)

## License

MIT, see [LICENSE](LICENSE).
