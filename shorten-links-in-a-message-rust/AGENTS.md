# AGENTS.md

- Rust 1.70+. Build: `cargo build`. Run: `cargo run -- [--recipient <email|phone|id>] [--campaign <name>] < message.txt`.
- Env: `LINKBREAKERS_TOKEN` (workspace API token with `links:write`). Never commit it.
- Prints the rewritten message on stdout; each replacement and each address not shortened on stderr. New links use platform credits; a reused link costs nothing.
- Crate call used: `linkbreakers::apis::links_api::links_service_shorten_text(&config, ShortenTextRequest, None)` (the last argument is the optional idempotency key), REST `POST /v1/links/shorten-text`.
- Up to 50 distinct addresses and 100,000 characters per message.
