# AGENTS.md

- Rust stable with Cargo. Dependencies download on the first build.
- Env (from `.env` or the environment, never committed): `LINKBREAKERS_TOKEN` (scopes `links:read`, `links:write`, `workflows:read`, `workflows:write`, `analytics:read`); optional `LINKBREAKERS_API_URL`.
- Create: `cargo run -- create <url-a> <url-b> [--name <name>] [--weights 50/50]` creates one real link (uses platform credits), a Traffic split step and a second redirect; ids go to `ab-test.json`, the QR code to `qr-code.svg`.
- Then: `cargo run -- results`, `cargo run -- end <A|B>`, `cargo run -- cleanup` (deletes the link).
- Test visits: `./simulate-scans.sh <scan-url> [phones] [returns]` (curl, one cookie jar per simulated phone).
- Test: `cargo test` (wiremock stand-in for the API, no token, no network). Also `cargo clippy --all-targets` and `cargo fmt --check`.
- SDK calls (`linkbreakers` crate =1.205.2): `links_api::links_service_create`, `links_service_get` (include `qrcodeSignedUrl`), `links_service_delete`, `workflow_steps_api::workflow_steps_service_create` (with `insert_before`), `workflow_steps_service_connect` (branch id = variant id), `workflow_steps_service_update`, `analytics_api::analytics_service_get_traffic_split_results`.
