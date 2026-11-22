# AGENTS.md

- Java 17+ and Maven. Dependencies download on the first build.
- Env (from `.env` or the environment, never committed): `LINKBREAKERS_TOKEN` (scopes `links:read`, `links:write`, `webhooks:write`), `SLACK_WEBHOOK_URL`, `PUBLIC_URL` (public HTTPS base URL reaching `PORT`, default 8080), optional `LINKBREAKERS_WEBHOOK_ID`.
- Setup: `mvn -q compile exec:java -Dexec.args="setup <destination-url> [name]"` creates one real link (uses platform credits) and one webhook to `PUBLIC_URL/linkbreakers`; ids go to `linkbreakers-ids.properties`, the QR code to `qr-code.svg`.
- Serve: `mvn -q compile exec:java -Dexec.args=serve`. Cleanup: `mvn -q compile exec:java -Dexec.args=cleanup` deletes what setup created.
- Test: `mvn test` (test Ed25519 key, local Slack stand-in, no token, no network).
- SDK calls (`com.linkbreakers:linkbreakers-sdk` 1.204.0): `LinksApi.linksServiceCreate`, `linksServiceGet(id, List.of("qrcodeSignedUrl"))`, `linksServiceDelete`, `WebhooksApi.webhooksServiceCreate`, `webhooksServiceDelete`.
- The signature check follows https://linkbreakers.com/help/article/verify-webhook-signatures; `@authority` and `@path` come from `PUBLIC_URL`, not the incoming request.
