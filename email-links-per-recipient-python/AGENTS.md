# AGENTS.md

- Python 3.9+. Setup: `python -m venv .venv && . .venv/bin/activate && pip install -r requirements.txt`
- Env: `LINKBREAKERS_TOKEN` (workspace API token with `links:write`), read from `.env`. Never commit it.
- Run: `python email_links.py --campaign <name>` shortens `email.html` once per row of `recipients.csv` (`email,first_name`) and writes `out/<email>.eml`. Each recipient's links are new links: they use platform credits.
- SDK call used: `LinksApi.links_service_shorten_text(shorten_text_request=ShortenTextRequest(text=..., recipient=..., campaign=...))`, REST `POST /v1/links/shorten-text`. Answer: `text`, `links` (`original_url`, `short_url`, `link_id`, `reused`), `skipped` (`original_url`, `reason`, `message`).
- HTML `href` addresses and addresses in the text are both found; `&amp;` in an href is decoded for the destination. Sending is not part of this example.
- Check syntax: `python -m py_compile email_links.py`.
