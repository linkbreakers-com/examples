# QR code scans to Slack in real time, with a webhook (Java)

A small Java server that receives the [Linkbreakers](https://linkbreakers.com/developers?utm_source=github&utm_content=qr-code-scans-to-slack-webhook-java) scan webhook, checks its signature, and posts one Slack message per scan. A setup command creates the dynamic QR code and registers the webhook for it with the official Java SDK. No framework: the JDK's own HTTP server and client, plus the SDK.

```text
New scan of *Spring-menu* (linkbreak.ing/GRb0b1oSp): Amsterdam, NL · iOS mobile · Safari · 21:23:56 UTC
```

- **setup** creates a dynamic QR code (saved as `qr-code.svg`) and a webhook that fires when it is scanned
- **serve** listens on `POST /linkbreakers`, verifies each delivery, posts it to your Slack incoming webhook
- **cleanup** deletes the webhook and the QR code that setup created

Someone scans the code on your poster, menu or stand, and the people who should follow up see it in their channel a few seconds later, with where and on what device, instead of finding out from a dashboard the next day.

Video: [QR Code API: create QR codes in Python, get scans by webhook](https://www.youtube.com/watch?v=hNfzwlnIhr4) (the same create, webhook and signature flow, shown in Python). Written guide: [how webhooks work in Linkbreakers](https://linkbreakers.com/help/article/how-do-webhooks-work-in-linkbreakers?utm_source=github&utm_content=qr-code-scans-to-slack-webhook-java).

## Quickstart

You need Java 17+, Maven, and:

- a Linkbreakers workspace API token with the `links:read`, `links:write` and `webhooks:write` scopes ([create one here](https://app.linkbreakers.com/workspace/dashboard/api-tokens); [what tokens and scopes are](https://linkbreakers.com/help/article/what-are-api-tokens?utm_source=github&utm_content=qr-code-scans-to-slack-webhook-java))
- a Slack [incoming webhook URL](https://api.slack.com/messaging/webhooks) for the channel
- a public HTTPS URL that reaches port 8080 on your machine. While you try it, a tunnel does: `cloudflared tunnel --url http://localhost:8080` prints one (`https://<random>.trycloudflare.com`), so does `ngrok http 8080`

```bash
git clone https://github.com/linkbreakers-com/examples.git
cd examples/qr-code-scans-to-slack-webhook-java

cp .env.example .env     # then fill in LINKBREAKERS_TOKEN, SLACK_WEBHOOK_URL and PUBLIC_URL
mvn -q compile exec:java -Dexec.args="setup https://example.com/menu Spring-menu"
mvn -q compile exec:java -Dexec.args=serve
```

Scan `qr-code.svg` with your phone: the message arrives in Slack. When you are done, stop the server and run `mvn -q compile exec:java -Dexec.args=cleanup`.

`mvn test` runs the signature check and the whole server against a local stand-in for Slack, with a test key: no token, no credits, nothing sent.

## Sample output

A real run against the Linkbreakers API on 2026-12-01 (SDK 1.205.2), with a cloudflared quick tunnel as `PUBLIC_URL` and a local stand-in receiving the Slack calls:

```text
$ mvn -q compile exec:java -Dexec.args="setup https://www.example.com/spring-menu Spring-menu"
QR code   qr-code.svg
Scan URL  https://linkbreak.ing/GRb0b1oSp?lbsrc=qrcode
Opens     https://www.example.com/spring-menu
Webhook   99b63fa1-f5f7-4929-9d1a-e40f2fe9b540 -> https://longest-green-honor-coupled.trycloudflare.com/linkbreakers (WEBHOOK_STATUS_ACTIVE)
Link      ce8f5b58-0763-48aa-ba05-39992ddd0aa3

Ids saved in linkbreakers-ids.properties. Now run: mvn -q compile exec:java -Dexec.args=serve

$ mvn -q compile exec:java -Dexec.args=serve
Listening on http://localhost:8080/linkbreakers, verifying deliveries signed for https://longest-green-honor-coupled.trycloudflare.com/linkbreakers from webhook 99b63fa1-f5f7-4929-9d1a-e40f2fe9b540
Posted to Slack: New scan of *Spring-menu* (linkbreak.ing/GRb0b1oSp): Amsterdam, NL · iOS mobile · Safari · 21:23:56 UTC
^C
$ mvn -q compile exec:java -Dexec.args=cleanup
Deleted webhook 99b63fa1-f5f7-4929-9d1a-e40f2fe9b540
Deleted link    ce8f5b58-0763-48aa-ba05-39992ddd0aa3
```

What the Slack webhook URL received:

```json
{"text":"New scan of *Spring-menu* (linkbreak.ing/GRb0b1oSp): Amsterdam, NL · iOS mobile · Safari · 21:23:56 UTC"}
```

The test scan was a request to the scan URL with a phone browser's user agent. The message reached the Slack stand-in within 8 seconds of the scan. A plain `POST` to the endpoint without a signature was answered `401` and never reached Slack.

## How it works

**setup** (`App.java`) makes two SDK calls and saves the ids to `linkbreakers-ids.properties`:

```java
Link link = new LinksApi(client).linksServiceCreate(
        new CreateLinkRequest().destination(destination).name(name).addTagsItem("slack-alerts"),
        null).getLink();

Webhook webhook = new WebhooksApi(client).webhooksServiceCreate(
        new CreateWebhookRequest()
                .name("Scans to Slack: " + name)
                .endpointUrl(webhookUrl)                 // PUBLIC_URL + "/linkbreakers"
                .linkId(link.getId())                    // only this QR code
                .addTriggersItem(CreateWebhookRequest.TriggersEnum.KIND_ENTRY),
        null).getWebhook();
```

`linkId` limits the webhook to this one code; leave it out to hear about every link in the workspace. `KIND_ENTRY` means one delivery per visit, `visit.entered`, sent when the code is scanned or the short link opened. Without triggers a webhook also gets `visit.interacted` (a form sent), `visit.routed` and `visit.exited` ([the four events](https://linkbreakers.com/help/article/how-do-webhooks-work-in-linkbreakers?utm_source=github&utm_content=qr-code-scans-to-slack-webhook-java)). The QR image is drawn in the background, so setup asks `linksServiceGet(id, List.of("qrcodeSignedUrl"))` every 2 seconds until its signed URL is there, then downloads it.

**serve** (`WebhookServer.java`) handles each delivery in this order:

1. **Verify the signature** (`WebhookSignatureVerifier.java`). Linkbreakers signs every delivery with [HTTP Message Signatures](https://www.rfc-editor.org/rfc/rfc9421) and an Ed25519 key it publishes at `https://linkbreakers.com/.well-known/http-message-signatures-directory`. There is no shared secret. The verifier checks the body against `Content-Digest`, refuses an expired signature or another `tag`, rebuilds the signature base from the components `Signature-Input` lists, and checks it with the key whose `kid` matches `keyid`. Java has Ed25519 built in since Java 15, so this needs no crypto library. Keys are cached and fetched again only for an unknown `keyid`, which is how a key rotation reaches you. This is [Verify Linkbreakers webhook signatures](https://linkbreakers.com/help/article/verify-webhook-signatures?utm_source=github&utm_content=qr-code-scans-to-slack-webhook-java) in Java.
2. **Check it is your webhook**: the body's `webhook.id` must be the one setup created.
3. **Skip a retry already posted**: a retry carries the same `X-Linkbreakers-Delivery-ID`. The id is remembered only once Slack accepted the message.
4. **Post to Slack** (`SlackNotifier.java`): `{"text": ...}` to the incoming webhook URL, built by `ScanMessage.java` from `data.event`: the link's name and URL, `device.city`, `device.country`, `device.platformName`, `device.deviceType`, the browser or in-app browser, and `scannedAt`.

The answer tells Linkbreakers what to do next: `2xx` is delivered, anything else is retried, so when Slack is down the server answers `502` and the scan still reaches Slack on a later attempt.

## Limits

- **The signature covers the URL you registered.** `@authority` and `@path` come from `PUBLIC_URL`, not from what the server sees behind the tunnel or a proxy (which here is `localhost:8080`). If the public URL changes, a new quick tunnel for example, update the webhook's endpoint or run setup again.
- **Signatures last 5 minutes.** A server whose clock is off by more than that refuses every delivery.
- **Remembered delivery ids live in memory**, the last 10,000, and are lost on restart. Behind a load balancer or across restarts, keep them in your database.
- **One message per visit, not per person.** The same phone scanning twice sends two messages. The payload's `data.event.visitor` tells repeat visitors apart if you want to filter them.
- **Location comes from the visitor's IP address**, as the API resolves it, so a phone on a VPN or a carrier gateway can show another city.
- **Only Slack.** If all you want is a Slack message and no code of your own, Linkbreakers has a [native Slack integration](https://linkbreakers.com/help/article/linkbreakers-slack-integration-qr-scan-notifications-for-your-team?utm_source=github&utm_content=qr-code-scans-to-slack-webhook-java) that posts to a channel with no server. Use this example when your code needs to sit in between: your own message, a filter, a lookup in your CRM, or a different destination.

## Good to know

- Setup creates one link per run, which uses your plan's platform credits.
- Your plan sets how many webhooks a workspace can have ([how webhooks work](https://linkbreakers.com/help/article/how-do-webhooks-work-in-linkbreakers?utm_source=github&utm_content=qr-code-scans-to-slack-webhook-java)).
- The SDK is [`com.linkbreakers:linkbreakers-sdk`](https://central.sonatype.com/artifact/com.linkbreakers/linkbreakers-sdk), pinned to `1.205.2` in `pom.xml` so a later rename in the API cannot break a fresh build silently. When a call fails, `ApiException.getResponseBody()` holds the API's explanation; `App` prints it.
- Going further: [Java SDK quickstart](https://linkbreakers.com/help/article/java-sdk-quickstart?utm_source=github&utm_content=qr-code-scans-to-slack-webhook-java), [all developer docs](https://linkbreakers.com/developers?utm_source=github&utm_content=qr-code-scans-to-slack-webhook-java).

## License

MIT, see [LICENSE](../LICENSE).
