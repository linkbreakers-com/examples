# AGENTS.md

- Node 22+. Setup: `npm install`. Typecheck: `npm run typecheck`.
- Env: `LINKBREAKERS_TOKEN` (workspace API token with `links:write`), read from the environment. Never commit it. No account: `npx -y linkbreakers-cli signup --email <email>` saves a token for the CLI; for this script, create a token in the dashboard or read the one the CLI saved.
- Run: `npm start -- <campaign>` shortens `message.txt` once per row of `recipients.csv` (columns `phone,first_name`; phones with their country code). Each recipient's links are new links: they use platform credits.
- SDK call used: `LinksApi.linksServiceShortenText({ shortenTextRequest: { text, recipient, campaign } })`, REST `POST /v1/links/shorten-text`. Answer: `text`, `links[]` (`originalUrl`, `shortUrl`, `linkId`, `reused`), `skipped[]` (`originalUrl`, `reason`, `message`).
- Up to 50 distinct addresses per message. Sending the SMS is not part of this example.
