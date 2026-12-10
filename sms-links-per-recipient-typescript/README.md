# Replace every link in an SMS with a tracked short link per recipient (TypeScript)

Send the same SMS to a list of people and know which of them opened its links. This example takes one message with a few links and, for each recipient, asks the official [Linkbreakers](https://linkbreakers.com/developers?utm_source=github&utm_content=sms-links-per-recipient-typescript) TypeScript SDK to replace every link with a short link of that person's own, in one call per message.

- **In:** `message.txt` (the SMS, with `{first_name}`) and `recipients.csv` (`phone,first_name`)
- **Out:** one message per recipient, ready to send, with its short links; a click on one identifies the visitor by their phone number

## How it works

A short link is an address that sends the browser on to the real page, so each click passes through it and is counted. When the short link belongs to one person, the click also says who it was. `POST /v1/links/shorten-text` finds every `http(s)` address in the text, keeps the punctuation around it, creates the short links and returns the rewritten text. With `recipient`, the links are that person's.

## Quickstart

You need Node 22+ and a workspace API token with `links:write` ([create one](https://app.linkbreakers.com/workspace/dashboard/api-tokens)). No account yet? `npx -y linkbreakers-cli signup --email you@example.com` creates a free workspace (5 new links a month) and its token.

```bash
git clone https://github.com/linkbreakers-com/examples.git
cd examples/sms-links-per-recipient-typescript
npm install
export LINKBREAKERS_TOKEN=<your token>
npm start -- spring-booking-reminders
```

## Sample output

A real run against the live API (a new Free workspace, the default short domain `linkbreak.ing`):

```text
$ npm start --silent -- spring-booking-reminders
To +14155550123: Hi Jane, your table is booked for Friday: https://linkbreak.ing/XwdaM7MSp. Menu: https://linkbreak.ing/v6dap7MZMp.
  https://example.com/booking -> https://linkbreak.ing/XwdaM7MSp
  https://example.com/menu -> https://linkbreak.ing/v6dap7MZMp
To +14155550124: Hi Sam, your table is booked for Friday: https://linkbreak.ing/4xAtM7pSp. Menu: https://linkbreak.ing/fEeapNMZMp.
  https://example.com/booking -> https://linkbreak.ing/4xAtM7pSp
  https://example.com/menu -> https://linkbreak.ing/fEeapNMZMp
```

The same command a second time reuses each person's links, at no cost:

```text
$ npm start --silent -- spring-booking-reminders
To +14155550123: Hi Jane, your table is booked for Friday: https://linkbreak.ing/XwdaM7MSp. Menu: https://linkbreak.ing/v6dap7MZMp.
  https://example.com/booking -> https://linkbreak.ing/XwdaM7MSp (reused)
  https://example.com/menu -> https://linkbreak.ing/v6dap7MZMp (reused)
To +14155550124: Hi Sam, your table is booked for Friday: https://linkbreak.ing/4xAtM7pSp. Menu: https://linkbreak.ing/fEeapNMZMp.
  https://example.com/booking -> https://linkbreak.ing/4xAtM7pSp (reused)
  https://example.com/menu -> https://linkbreak.ing/fEeapNMZMp (reused)
```

## What to know

- Each recipient gets new links, and each new link uses platform credits. Run it with the same campaign again and each person's links are reused, at no cost.
- Addresses that could not be shortened stay as they were in the message and are printed with the reason (credits ran out, a refused address).
- The first click on a recipient's link does not prefill a form; later visits know the person. A forwarded message identifies whoever opens it as the original recipient.
- Sending the SMS is up to you: put your provider's send call where the script says so.
- Guide: [Replace every link in a message with a tracked short link](https://linkbreakers.com/help/article/replace-every-link-in-a-message-with-a-tracked-short-link?utm_source=github&utm_content=sms-links-per-recipient-typescript)
- For coding agents: the [`shorten-links-in-messages`](https://github.com/linkbreakers-com/agent-skills/tree/main/skills/shorten-links-in-messages) skill in `linkbreakers-com/agent-skills`.

## What you get

The next morning, the visitors list shows who opened their booking link and who did not, by phone number. You call the people who looked at the menu but did not confirm, instead of messaging everyone again.
