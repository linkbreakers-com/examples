use std::path::Path;
use std::time::Duration;

use ab_test_qr_code_traffic_split::{
    cleanup, create, download_qr_code, end, format_results, parse_weights, qr_code_url, results,
    AbTest, Plan,
};
use anyhow::{bail, Context, Result};
use linkbreakers::apis::configuration::Configuration;

const STATE: &str = "ab-test.json";

const USAGE: &str = "Usage:
  cargo run -- create <url-a> <url-b> [--name <name>] [--weights 50/50]
  cargo run -- results
  cargo run -- end <A|B>
  cargo run -- cleanup";

fn config() -> Result<Configuration> {
    let _ = dotenvy::dotenv();
    let token = std::env::var("LINKBREAKERS_TOKEN")
        .ok()
        .filter(|t| !t.is_empty())
        .context("set LINKBREAKERS_TOKEN (in .env or the environment)")?;
    let mut cfg = Configuration::new();
    cfg.bearer_access_token = Some(token);
    if let Ok(url) = std::env::var("LINKBREAKERS_API_URL") {
        if !url.is_empty() {
            cfg.base_path = url;
        }
    }
    Ok(cfg)
}

fn load() -> Result<AbTest> {
    let text = std::fs::read_to_string(STATE)
        .with_context(|| format!("read {STATE}: run create first"))?;
    Ok(serde_json::from_str(&text)?)
}

fn save(test: &AbTest) -> Result<()> {
    std::fs::write(STATE, serde_json::to_string_pretty(test)? + "\n")
        .with_context(|| format!("write {STATE}"))
}

#[tokio::main]
async fn main() -> Result<()> {
    let args: Vec<String> = std::env::args().skip(1).collect();
    match args.first().map(String::as_str) {
        Some("create") => {
            let mut positional = Vec::new();
            let mut name = "A/B test".to_owned();
            let mut weights = (50, 50);
            let mut rest = args[1..].iter();
            while let Some(arg) = rest.next() {
                match arg.as_str() {
                    "--name" => name = rest.next().context("--name needs a value")?.clone(),
                    "--weights" => {
                        weights = parse_weights(rest.next().context("--weights needs a value")?)?
                    }
                    _ => positional.push(arg.clone()),
                }
            }
            let [url_a, url_b] = positional.as_slice() else {
                bail!("{USAGE}")
            };
            let cfg = config()?;
            let plan = Plan {
                name,
                variants: vec![
                    ("A".to_owned(), weights.0, url_a.clone()),
                    ("B".to_owned(), weights.1, url_b.clone()),
                ],
            };
            let test = create(&cfg, &plan).await?;
            save(&test)?;

            println!("Link       {}", test.link_id);
            println!("Scan URL   {}", test.scan_url);
            println!(
                "Split step {} (sticky: a returning visitor keeps their variant)",
                test.split_step_id
            );
            for v in &test.variants {
                println!(
                    "  {} {:>3}%  -> {}   (variant {})",
                    v.label, v.weight, v.destination, v.id
                );
            }
            let signed = qr_code_url(&cfg, &test.link_id, 30, Duration::from_secs(2)).await?;
            let file = download_qr_code(&cfg, &signed, Path::new(".")).await?;
            println!("QR code    {file}");
            println!("\nSaved in {STATE}. Print or scan the code, then: cargo run -- results");
        }
        Some("results") => {
            let test = load()?;
            let r = results(&config()?, &test).await?;
            println!("Traffic split on {}\n", test.scan_url);
            print!("{}", format_results(&r));
        }
        Some("end") => {
            let winner = args.get(1).context(USAGE)?;
            let test = load()?;
            let ended = end(&config()?, &test, winner).await?;
            save(&ended)?;
            for v in &ended.variants {
                println!("{} {:>3}%  -> {}", v.label, v.weight, v.destination);
            }
            println!(
                "\nEveryone now goes to {winner}. Past results stay readable: cargo run -- results"
            );
        }
        Some("cleanup") => {
            let test = load()?;
            cleanup(&config()?, &test).await?;
            std::fs::remove_file(STATE).ok();
            println!("Deleted link {} and its workflow.", test.link_id);
        }
        _ => bail!("{USAGE}"),
    }
    Ok(())
}
