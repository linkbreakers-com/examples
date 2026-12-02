# Change a QR code's destination after printing (Go)

Create a dynamic QR code with the [Linkbreakers Go SDK](https://github.com/linkbreakers-com/linkbreakers-go), print it, then send it to a different page later without reprinting: the code stays the same, only the redirect behind it changes. The program checks the change by opening the short link the way a phone does.

- **In:** a destination URL, later a new one
- **Out:** the QR code as an SVG, and a check that the printed code now opens the new page

<img src="sample-qr.png" width="160" alt="A QR code created by this example. It opens https://linkbreak.ing/hTI5QyoZM, which first redirected to https://example.com/menu/lunch and, after one change command, to https://example.com/menu/dinner.">

## Quickstart

```bash
git clone https://github.com/linkbreakers-com/examples.git
cd examples/change-qr-code-destination-after-printing-go
cp .env.example .env              # add your workspace API token
go run . create -name "Table menu" https://example.com/menu/lunch
go run . change <link-id> https://example.com/menu/dinner
```

Create a token in the [dashboard](https://app.linkbreakers.com/workspace/dashboard/api-tokens?utm_source=github&utm_content=change-qr-code-destination-after-printing-go) with the `links:read`, `links:write`, `workflows:read` and `workflows:write` scopes ([what scopes are](https://linkbreakers.com/help/article/api-token-scopes?utm_source=github&utm_content=change-qr-code-destination-after-printing-go)). `go test ./...` runs the code against a mocked API, with no token and no credits.

## What a run looks like

Real output against the live API, on 2026-12-02:

```text
$ go run . create -name "Table menu" https://example.com/menu/lunch
Link id:     330d87a0-7061-418f-86ae-57b8f21b000b
Short link:  https://linkbreak.ing/hTI5QyoZM
QR code:     hTI5QyoZM.svg
Destination: https://example.com/menu/lunch

$ go run . change 330d87a0-7061-418f-86ae-57b8f21b000b https://example.com/menu/dinner
Redirect step 357ccd7f-bd27-4832-a594-05e2773af971
  was  https://example.com/menu/lunch
  now  https://example.com/menu/dinner
Checked: https://linkbreak.ing/hTI5QyoZM now redirects to https://example.com/menu/dinner (3.3s after the update)
```

The QR code encodes `https://linkbreak.ing/hTI5QyoZM?lbsrc=qrcode`; the `lbsrc` parameter is how Linkbreakers tells a scan from a click on the short link, and it is passed on to the destination.

## How it works

The destination is **not a field of the link**. `LinksServiceUpdate` changes the name, tags, folder or fallback destination, but a scan goes wherever the link's workflow sends it. A link created with only a destination gets a two-step workflow: an entry step, then a **Redirect** step holding the URL. So:

1. **`LinksServiceCreate`** creates the link, then **`LinksServiceGet`** with `Include([]string{"qrcodeSignedUrl"})` returns a signed URL for the QR code, which is drawn in the background (the program asks every second, for up to 30 seconds) and saved as `<shortlink>.svg`.
2. **`WorkflowStepsServiceList`** returns the link's steps; the redirect step is the one with `payload.clientRedirect`.
3. **`WorkflowStepsServiceUpdate`** sends the new `payload.clientRedirect.destination`. The payload replaces the old one, so the step's `conversionTracking` setting is sent back unchanged.
4. The program then requests the short link without following the redirect and reads the `Location` header, until it is the new URL. The change reached every server within a few seconds in our runs (3.3 s above). Each of these requests is recorded as a visit on the link.

Over plain HTTP the same thing is `GET /v1/links/{linkId}/workflow-steps`, then `PATCH /v1/links/{linkId}/workflow-steps/{stepId}` with `{"payload": {"clientRedirect": {"destination": "https://..."}}}` ([API guide](https://linkbreakers.com/help/article/how-to-use-the-linkbreakers-api?utm_source=github&utm_content=change-qr-code-destination-after-printing-go)).

## Workflows with more than one redirect

A link can route visitors by country, language, device or time, with one Redirect step per route ([what a workflow is](https://linkbreakers.com/help/article/what-is-a-workflow-in-linkbreakers-and-how-it-powers-automation?utm_source=github&utm_content=change-qr-code-destination-after-printing-go)). Then `change` lists every redirect step with its current URL and asks for the one to change:

```bash
go run . change -step <redirect-step-id> <link-id> https://example.com/menu/dinner
```

A workflow that ends on a page instead (a form, a contact card, a message) has no destination URL, and `change` says so.

## Notes

- Clean up with `go run . delete <link-id>`. The printed code then stops working.
- To change destinations on a schedule (lunch menu at noon, dinner menu at 6 pm) without running any code, a time condition in the workflow does it: [how to make a QR code menu change between lunch and dinner](https://linkbreakers.com/help/article/how-to-make-a-qr-code-menu-change-between-lunch-and-dinner?utm_source=github&utm_content=change-qr-code-destination-after-printing-go).
- [Dynamic vs static QR codes](https://linkbreakers.com/help/article/dynamic-vs-static-qr-codes-key-differences?utm_source=github&utm_content=change-qr-code-destination-after-printing-go): why a static code can never change, and a dynamic one can.
