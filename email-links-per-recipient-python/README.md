# Replace every link in an HTML email with a tracked short link per recipient (Python)

Send one newsletter or announcement to a list and see which of the people on it opened its links. For each recipient, this example asks the official [Linkbreakers](https://linkbreakers.com/developers?utm_source=github&utm_content=email-links-per-recipient-python) Python SDK to replace every link of the HTML email, in the `href`s and in the text, with short links of that person's own, in one call per email.

- **In:** `email.html` (with `{first_name}`) and `recipients.csv` (`email,first_name`)
- **Out:** `out/<email>.eml`, one ready-to-send email per recipient; a click on one of its links identifies the visitor by their email

## How it works

A short link is an address that forwards the browser to the real page, so every click passes through it and is counted. When each person has their own short links, the click also says who it was. `POST /v1/links/shorten-text` finds every `http(s)` address in plain text, Markdown or HTML, leaves the punctuation and markup as they were, and returns the rewritten email.

## Quickstart

You need Python 3.9+ and a workspace API token with `links:write` ([create one](https://app.linkbreakers.com/workspace/dashboard/api-tokens)). No account yet? `npx -y linkbreakers-cli signup --email you@example.com` creates a free workspace (5 new links a month) and its token.

```bash
git clone https://github.com/linkbreakers-com/examples.git
cd examples/email-links-per-recipient-python
python -m venv .venv && . .venv/bin/activate
pip install -r requirements.txt
cp .env.example .env          # then paste your token after LINKBREAKERS_TOKEN=
python email_links.py --campaign spring-menu
```

## Sample output

A real run against the live API (a new Free workspace, the default short domain `linkbreak.ing`):

```text
$ python email_links.py --campaign spring-menu
jane@example.com
  https://example.com/menu?season=spring&lang=en -> https://linkbreak.ing/hLyap7pSM
  https://example.com/booking -> https://linkbreak.ing/hRmtMNMSMp
sam@example.com
  https://example.com/menu?season=spring&lang=en -> https://linkbreak.ing/KZkaMNpZM
  https://example.com/booking -> https://linkbreak.ing/dSCtp7pZMp
```

The HTML part of `out/jane@example.com.eml`: the `href` and the address in the text are both Jane's short links, the markup as it was:

```html
<p>Hi Jane,</p>
<p>Our spring menu is out: <a href="https://linkbreak.ing/hLyap7pSM">see it here</a>.</p>
<p>Book a table at https://linkbreak.ing/hRmtMNMSMp, or reply to this email.</p>
```

## What to know

- Each recipient gets new links, and each new link uses platform credits. Running it again with the same campaign reuses each person's links at no cost.
- An address that could not be shortened stays as it was in the email and is printed with the reason.
- The first click on a recipient's link does not prefill a form; later visits know the person. A forwarded email identifies whoever opens its links as the original recipient.
- Up to 50 distinct addresses per email.
- Guide: [Replace every link in a message with a tracked short link](https://linkbreakers.com/help/article/replace-every-link-in-a-message-with-a-tracked-short-link?utm_source=github&utm_content=email-links-per-recipient-python)
- For coding agents: the [`shorten-links-in-messages`](https://github.com/linkbreakers-com/agent-skills/tree/main/skills/shorten-links-in-messages) skill in `linkbreakers-com/agent-skills`.

## What you get

A day after the send, the visitors list shows by email who opened the menu and who went on to the booking page. You follow up the people who looked but did not book, the same day, instead of sending everyone a reminder.
