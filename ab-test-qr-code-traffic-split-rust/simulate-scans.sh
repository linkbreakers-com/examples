#!/usr/bin/env bash
# Sends test visits to a scan URL and prints where each one was sent.
# Each "phone" gets its own cookie jar, so it counts as its own device, the
# way a real phone keeps its Linkbreakers cookie between visits.
#   ./simulate-scans.sh <scan-url> [phones] [returns]
# phones: new devices (default 40). returns: extra visits by the first phone
# (default 3), to show it stays on its variant.
set -euo pipefail
url="${1:?usage: ./simulate-scans.sh <scan-url> [phones] [returns]}"
phones="${2:-40}"
returns="${3:-3}"
agents=(
  "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Mobile/15E148 Safari/604.1"
  "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
  "Mozilla/5.0 (Linux; Android 14; SM-S921B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36"
  "Mozilla/5.0 (iPhone; CPU iPhone OS 17_6 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) CriOS/131.0.6778.73 Mobile/15E148 Safari/604.1"
)
jars="$(mktemp -d)"
trap 'rm -rf "$jars"' EXIT

visit() { # jar, user agent
  curl -s -o /dev/null -b "$1" -c "$1" -A "$2" -w '%{redirect_url}' "$url" | sed 's/?.*//'
}

sent=()
for ((i = 0; i < phones; i++)); do
  sent+=("$(visit "$jars/$i" "${agents[i % ${#agents[@]}]}")")
done
printf '%s\n' "${sent[@]}" | sort | uniq -c | sed 's/^ */new phones: /'
echo "phone 1, visit 1: ${sent[0]}"

for ((r = 1; r <= returns; r++)); do
  echo "phone 1, visit $((r + 1)): $(visit "$jars/0" "${agents[0]}")"
done

echo "link preview (Slackbot): $(curl -s -o /dev/null -A 'Slackbot-LinkExpanding 1.0 (+https://api.slack.com/robots)' -w '%{redirect_url}' "$url" | sed 's/?.*//')"
