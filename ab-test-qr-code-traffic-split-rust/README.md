# A/B test a QR code with a traffic split (Rust)

One printed QR code, two landing pages: half the people who scan it get page A, half get page B, and a returning visitor always gets the same one. This Rust program builds that with the official [Linkbreakers](https://linkbreakers.com/developers?utm_source=github&utm_content=ab-test-qr-code-traffic-split-rust) Rust SDK, saves the QR code, reads back how many visitors each page received, and ends the test by sending everyone to the page you pick.

```text
Variant     Weight   Share  Visitors  Visits
A              50%   52.5%        21      21
B              50%   47.5%        19      22

Total: 40 visitors, 43 visits. Bots and link previews left out: 1.
Not enough data yet: every variant needs 100 visitors.
```

- **create** makes a dynamic QR code whose workflow is: scan, then a **Traffic split** step (50/50 by default), then a redirect to page A or page B. Saves `qr-code.svg`.
- **results** prints visitors and visits per page, with bots and link previews left out.
- **end A** (or **end B**) sets that page to 100% and the other to 0%. The QR code stays the same; past results stay readable.
- **cleanup** deletes the link.

A menu, a flyer or a product label is printed once, so you cannot reprint it every time you want to try a different page. With the split behind the code, you can find out whether the short menu or the long one, the discount or the free gift, gets more people through, on the same printed piece, and switch everyone to the better page without touching the print.

**What an A/B test is, and how a link does it:** each visitor is assigned to one version, and you compare the groups. Here the assignment happens on the server when the QR code is scanned: Linkbreakers hashes the split step's id with the visitor's device id into a bucket from 0 to 99, and the buckets decide the page. The same device always lands in the same bucket, so a returning visitor keeps their version with nothing stored. The full explanation, with sources: [how A/B split testing a link works](https://linkbreakers.com/help/article/how-ab-testing-a-link-works?utm_source=github&utm_content=ab-test-qr-code-traffic-split-rust). The same thing in the dashboard, without code: [how to A/B test a QR code or link with a traffic split](https://linkbreakers.com/help/article/how-to-ab-test-a-qr-code-or-link-with-a-traffic-split?utm_source=github&utm_content=ab-test-qr-code-traffic-split-rust).

## Quickstart

You need Rust with Cargo (stable; run here with 1.100.1) and a Linkbreakers workspace API token with the `links:read`, `links:write`, `workflows:read`, `workflows:write` and `analytics:read` scopes ([create one here](https://app.linkbreakers.com/workspace/dashboard/api-tokens); [what tokens and scopes are](https://linkbreakers.com/help/article/what-are-api-tokens?utm_source=github&utm_content=ab-test-qr-code-traffic-split-rust)).

```bash
git clone https://github.com/linkbreakers-com/examples.git
cd examples/ab-test-qr-code-traffic-split-rust

cp .env.example .env     # then fill in LINKBREAKERS_TOKEN
cargo run -- create https://example.com/menu-short https://example.com/menu-long --name "Menu A/B test"
```

Scan `qr-code.svg` with a few phones, then:

```bash
cargo run -- results
cargo run -- end A       # when you have decided
cargo run -- cleanup     # deletes the link when you are done
```

`--weights 70/30` gives page A 70% and page B 30%. The ids are saved in `ab-test.json`, which the other commands read.

`cargo test` runs the whole flow against a local stand-in for the API (wiremock): no token, no network, no credits.

## Sample output

A real run against the Linkbreakers API on 2026-12-01 (Rust 1.100.1, `linkbreakers` crate 1.205.2):

```text
$ cargo run -- create https://www.example.com/menu-short https://www.example.com/menu-long --name "Menu A/B test"
Link       dbe8896e-edeb-40ac-a062-0e1f1c2fe0e4
Scan URL   https://linkbreak.ing/GDD7hQoZM
Split step 43326b14-ffa4-4670-9e02-8cd3af36cc71 (sticky: a returning visitor keeps their variant)
  A  50%  -> https://www.example.com/menu-short   (variant 9a470b38-f364-4d23-969a-b049618d338b)
  B  50%  -> https://www.example.com/menu-long   (variant d67fac29-6bc4-4da5-8b8e-65099b6cd81c)
QR code    qr-code.svg

Saved in ab-test.json. Print or scan the code, then: cargo run -- results

$ ./simulate-scans.sh "https://linkbreak.ing/GDD7hQoZM?lbsrc=qrcode"
new phones: 19 https://www.example.com/menu-long
new phones: 21 https://www.example.com/menu-short
phone 1, visit 1: https://www.example.com/menu-long
phone 1, visit 2: https://www.example.com/menu-long
phone 1, visit 3: https://www.example.com/menu-long
phone 1, visit 4: https://www.example.com/menu-long
link preview (Slackbot): https://www.example.com/menu-long

$ cargo run -- results
Traffic split on https://linkbreak.ing/GDD7hQoZM

Variant     Weight   Share  Visitors  Visits
A              50%   52.5%        21      21
B              50%   47.5%        19      22

Total: 40 visitors, 43 visits. Bots and link previews left out: 1.
Not enough data yet: every variant needs 100 visitors.

$ cargo run -- end A
A 100%  -> https://www.example.com/menu-short
B   0%  -> https://www.example.com/menu-long

Everyone now goes to A. Past results stay readable: cargo run -- results

$ ./simulate-scans.sh "https://linkbreak.ing/GDD7hQoZM?lbsrc=qrcode" 10 0
new phones: 10 https://www.example.com/menu-short
phone 1, visit 1: https://www.example.com/menu-short
link preview (Slackbot): https://www.example.com/menu-short

$ cargo run -- results
Traffic split on https://linkbreak.ing/GDD7hQoZM

Variant     Weight   Share  Visitors  Visits
A             100%   62.0%        31      31
B               0%   38.0%        19      22

Total: 50 visitors, 53 visits. Bots and link previews left out: 2.
Not enough data yet: every variant needs 100 visitors.

$ cargo run -- cleanup
Deleted link dbe8896e-edeb-40ac-a062-0e1f1c2fe0e4 and its workflow.
```

**These scans were simulated, not real phones.** `simulate-scans.sh` sends requests to the scan URL with `curl`, each "phone" with a phone browser's user agent and its own cookie jar, which is what makes it a separate device to Linkbreakers. Phone 1 came back three more times and stayed on page B every time, which is the sticky assignment at work: its 4 visits count as 1 visitor and 4 visits, hence B's 19 visitors and 22 visits. The Slackbot request was routed like anyone else (a link preview needs an answer) and left out of the results. The QR code saved by `create` decodes to `https://linkbreak.ing/GDD7hQoZM?lbsrc=qrcode` (checked with `zbarimg`); the link was deleted after the run.

## How it works

**create** (`src/lib.rs`, `create`) makes five SDK calls:

```rust
// 1. A link to page A. Its workflow starts as: scan -> redirect to A.
let created = links_api::links_service_create(cfg, request, None).await?;

// 2. The split, inserted in front of that redirect: the scan now leads to the split.
let mut body = WorkflowStepsServiceCreateBody::new();
body.event_action = Some(EventAction::EventActionTrafficSplit);
body.payload = Some(Box::new(split_payload(vec![
    TrafficSplitVariant { label: Some("A".into()), weight: Some(50), ..Default::default() },
    TrafficSplitVariant { label: Some("B".into()), weight: Some(50), ..Default::default() },
])));
body.insert_before = Some(redirect_to_a.clone());
let split = workflow_steps_api::workflow_steps_service_create(cfg, &link_id, body, None).await?;

// 3. A second redirect, to page B.
// 4 and 5. Each variant's branch connected to its redirect. The branch id is
//    the variant id the server generated in step 2.
workflow_steps_api::workflow_steps_service_connect(
    cfg, &link_id, &split_id, &variant_id,
    WorkflowStepsServiceConnectBody { next_step_id: Some(redirect_id) }, None,
).await?;
```

- **`insert_before`** puts the new step between the scan and the redirect in one call. A split has no single "next", so its variants lead nowhere until each is connected, which is what steps 4 and 5 do.
- **Variant ids are left empty** on create: the server generates them once, and each one is also the branch id you connect.
- **`sticky` is left out**, so it takes its default, `true`: the variant comes from a hash of the step id and the device id, and a returning device keeps it. Set `sticky: Some(false)` only to share traffic (every visit drawn afresh), never for a test.
- **The link's fallback URL is page A**, so if a variant were ever left unconnected its visitors would still land somewhere.

The QR image is drawn in the background, so `create` asks `links_service_get(id, Some(vec!["qrcodeSignedUrl"]))` every 2 seconds until its signed URL is there, then downloads it at once (signed URLs expire).

**results** calls `analytics_api::analytics_service_get_traffic_split_results` with the link and step ids. Each variant comes back with its weight, `visitors` (distinct devices), `visits` and `visitor_share`; the response adds `automated_visits_excluded`, `enough_data` (false until every variant with a weight above 0 has 100 visitors) and `sample_ratio_mismatch` (the real split is further from the weights than chance explains). The program prints all of it and never names a winner, because the split counts who was sent where, not what they did next.

**end** sends the split back with `workflow_steps_service_update`, every variant with its `id` and its `next_step_id`, the winner at 100 and the other at 0. Keeping the ids keeps past results under the same variants; leaving `sticky` out keeps its setting.

## Limits

- **It counts arrivals, not outcomes.** To compare what visitors did on each page (bought, booked, signed up), give each page its own UTM tags and compare them in your analytics, or put a form step on each branch.
- **Not enough data below 100 visitors per variant.** On a 50/50, the real split typically lands about 10 points from 50% at 100 visitors, 3 at 1,000 and 1 at 10,000 ([the table and how it was measured](https://linkbreakers.com/help/article/how-to-ab-test-a-qr-code-or-link-with-a-traffic-split?utm_source=github&utm_content=ab-test-qr-code-traffic-split-rust)). The run above, at 40 visitors, is a demonstration, not a result.
- **A device, not a person.** The visitor is the cookie Linkbreakers sets: a person on two devices, in private browsing or in some in-app browsers counts as more than one visitor.
- **Keep the variant order** if you change weights: the order decides which buckets go where. Changing 90/10 to 80/20 moves only visitors near the boundary.
- **Two variants here.** A split takes 2 to 20, with whole-percent weights adding up to 100; `Plan` in `src/lib.rs` takes any number, the command line only A and B.

## Good to know

- `create` makes one link per run, which uses your plan's platform credits. Traffic split is on every plan.
- The SDK is [`linkbreakers` on crates.io](https://crates.io/crates/linkbreakers), pinned to `=1.205.2` in `Cargo.toml` so a later rename in the API cannot break a fresh build silently. When a call fails, the error printed includes the API's own explanation (`ResponseContent.content`), not only the status code (the SDK's own error message shows only the status). One known catch of the pinned crate: a response holding an enum value added to the API after 1.205.2, such as a new kind of workflow step on the link, fails to parse. If `create` or `results` fails with `unknown variant`, move the pin to the latest version.
- To test only some visitors (one country, one language), put a condition step in front of the split; a split has no rules of its own.
- Going further: [Rust SDK quickstart](https://linkbreakers.com/help/article/rust-sdk-quickstart?utm_source=github&utm_content=ab-test-qr-code-traffic-split-rust), [all developer docs](https://linkbreakers.com/developers?utm_source=github&utm_content=ab-test-qr-code-traffic-split-rust).

## License

MIT, see [LICENSE](../LICENSE).
