//! Reads a message on stdin, prints it with every link replaced by a tracked short link.
//! Usage: shorten-links-in-a-message [--recipient <email|phone|id>] [--campaign <name>] < message.txt
use std::io::Read;

use anyhow::{bail, Context, Result};
use linkbreakers::{apis::configuration::Configuration, apis::links_api, models::ShortenTextRequest};

#[tokio::main]
async fn main() -> Result<()> {
    let token = std::env::var("LINKBREAKERS_TOKEN")
        .context("set LINKBREAKERS_TOKEN (no account? npx -y linkbreakers-cli signup --email you@example.com)")?;

    let mut recipient = None;
    let mut campaign = None;
    let mut args = std::env::args().skip(1);
    while let Some(arg) = args.next() {
        match arg.as_str() {
            "--recipient" => recipient = args.next(),
            "--campaign" => campaign = args.next(),
            other => bail!("unknown argument {other}"),
        }
    }

    let mut text = String::new();
    std::io::stdin().read_to_string(&mut text)?;
    if text.trim().is_empty() {
        bail!("no text on stdin");
    }

    let mut config = Configuration::new();
    config.bearer_access_token = Some(token);

    let mut request = ShortenTextRequest::new(text);
    request.recipient = recipient;
    request.campaign = campaign;

    let result = links_api::links_service_shorten_text(&config, request, None)
        .await
        .map_err(|e| anyhow::anyhow!("{e:?}"))?;

    print!("{}", result.text.unwrap_or_default());
    for link in result.links.unwrap_or_default() {
        eprintln!(
            "{} -> {}{}",
            link.original_url.unwrap_or_default(),
            link.short_url.unwrap_or_default(),
            if link.reused.unwrap_or(false) { " (reused)" } else { "" }
        );
    }
    for skipped in result.skipped.unwrap_or_default() {
        eprintln!(
            "Not shortened: {} ({}: {})",
            skipped.original_url.unwrap_or_default(),
            skipped.reason.map(|r| r.to_string()).unwrap_or_default(),
            skipped.message.unwrap_or_default()
        );
    }
    Ok(())
}
