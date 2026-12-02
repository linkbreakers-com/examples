# AGENTS.md

- Go 1.23+. Dependencies download on the first `go run`.
- Env: `LINKBREAKERS_TOKEN` (workspace API token, scopes `links:read`, `links:write`, `workflows:read`, `workflows:write`), read from `.env` or the environment. Never commit it.
- Create: `go run . create -name "Lunch menu" <url>` prints the link id and writes `<shortlink>.svg`. Each run creates a real link and uses platform credits.
- Change: `go run . change [-step <id>] <link-id> <new-url>` updates the redirect workflow step, then requests the short link (recorded as a visit) until it redirects to the new URL.
- Delete: `go run . delete <link-id>`.
- Test: `go test ./...` (mocked API, no token, no credits). Also `go vet ./...`.
- The destination is not a field of `LinksServiceUpdate`: it lives on the link's redirect step (`WorkflowStepsServiceList`, then `WorkflowStepsServiceUpdate` with `payload.clientRedirect.destination`).
