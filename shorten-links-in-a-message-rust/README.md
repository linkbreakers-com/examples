# Replace every link in a message with a tracked short link (Rust)

A small command line tool: pipe in a message (an SMS, an email, a notification), get it back with every link replaced by a tracked short link, with the official [Linkbreakers](https://linkbreakers.com/developers?utm_source=github&utm_content=shorten-links-in-a-message-rust) Rust crate `linkbreakers`. Add `--recipient` and the links are that person's, so a click tells you who opened it.

- **In:** a message on stdin, plain text, Markdown or HTML
- **Out:** the same message on stdout with short links in place of its `http(s)` addresses, punctuation kept; what changed on stderr

## How it works

A short link is an address that sends the browser on to the real page, so every click passes through it and is counted. Finding the links in a message by hand means a pattern, care with the full stop or bracket after an address, and one create call per link. `POST /v1/links/shorten-text` does it in one call: it finds the addresses, keeps the punctuation outside them, skips links that are already yours, reuses links made before for the same campaign, and returns the rewritten text.

## Quickstart

You need Rust 1.70+ and a workspace API token with `links:write` ([create one](https://app.linkbreakers.com/workspace/dashboard/api-tokens)). No account yet? `npx -y linkbreakers-cli signup --email you@example.com` creates a free workspace (5 new links a month) and its token.

```bash
git clone https://github.com/linkbreakers-com/examples.git
cd examples/shorten-links-in-a-message-rust
export LINKBREAKERS_TOKEN=<your token>
cargo run -- --recipient jane@example.com --campaign shipping < message.txt
```

## Sample output

A real run against the live API (a new Free workspace, the default short domain `linkbreak.ing`). The full stop and the closing bracket after the addresses stay outside the short links:

```text
$ cargo run -q -- --recipient jane@example.com --campaign shipping < message.txt
Hi Jane, your order has shipped. Track it at https://linkbreak.ing/RABzM7pSp, and see the care guide (https://linkbreak.ing/RAozp7MZMp).
https://example.com/track/8812 -> https://linkbreak.ing/RABzM7pSp
https://example.com/care -> https://linkbreak.ing/RAozp7MZMp
```

The first line is stdout (the message to send); the two after it are stderr.

## What to know

- Up to 50 distinct addresses and 100,000 characters per message.
- An address that could not be shortened (credits ran out, a refused address) stays as it was and is listed with the reason.
- The first click on a recipient's link does not prefill a form; later visits know the person. A forwarded message identifies whoever opens it as the recipient.
- Guide: [Replace every link in a message with a tracked short link](https://linkbreakers.com/help/article/replace-every-link-in-a-message-with-a-tracked-short-link?utm_source=github&utm_content=shorten-links-in-a-message-rust)
- For coding agents: the [`shorten-links-in-messages`](https://github.com/linkbreakers-com/agent-skills/tree/main/skills/shorten-links-in-messages) skill in `linkbreakers-com/agent-skills`.

## What you get

Your shipping notifications go out with one link per customer. When a customer opens the tracking page three times in a day, you see it on their visitor profile and can reach out before they write to support.
