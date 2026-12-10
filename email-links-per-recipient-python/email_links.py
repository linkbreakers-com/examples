"""Shorten every link of an HTML email once per recipient, so a click says who opened it.
Writes one .eml file per recipient to out/; sending them is left to your email tool.
"""
import argparse
import csv
import os
import sys
from email.message import EmailMessage
from pathlib import Path

from dotenv import load_dotenv
from linkbreakers import ApiClient, Configuration, LinksApi, ShortenTextRequest


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--campaign", default="email-example")
    parser.add_argument("--subject", default="Our spring menu is out")
    parser.add_argument("--sender", default="hello@example.com")
    args = parser.parse_args()

    load_dotenv()
    token = os.environ.get("LINKBREAKERS_TOKEN")
    if not token:
        sys.exit("Set LINKBREAKERS_TOKEN (no account? npx -y linkbreakers-cli signup --email you@example.com)")

    template = Path("email.html").read_text(encoding="utf-8")
    out = Path("out")
    out.mkdir(exist_ok=True)

    configuration = Configuration(access_token=token, host="https://api.linkbreakers.com")
    with ApiClient(configuration) as api_client, open("recipients.csv", newline="", encoding="utf-8") as f:
        links_api = LinksApi(api_client)
        for row in csv.DictReader(f):
            result = links_api.links_service_shorten_text(
                shorten_text_request=ShortenTextRequest(
                    text=template.replace("{first_name}", row["first_name"]),
                    recipient=row["email"],
                    campaign=args.campaign,
                )
            )

            print(row["email"])
            for link in result.links or []:
                print(f"  {link.original_url} -> {link.short_url}{' (reused)' if link.reused else ''}")
            for skipped in result.skipped or []:
                reason = getattr(skipped.reason, "value", skipped.reason)
                print(f"  Not shortened: {skipped.original_url} ({reason}: {skipped.message})", file=sys.stderr)

            message = EmailMessage()
            message["From"] = args.sender
            message["To"] = row["email"]
            message["Subject"] = args.subject
            message.set_content("This email is best read in HTML.")
            message.add_alternative(result.text, subtype="html")
            (out / f"{row['email']}.eml").write_bytes(bytes(message))


if __name__ == "__main__":
    main()
