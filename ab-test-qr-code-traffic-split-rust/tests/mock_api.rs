//! The whole flow against a local stand-in for the Linkbreakers API: no token,
//! no network, no credits.

use std::time::Duration;

use ab_test_qr_code_traffic_split::{
    create, download_qr_code, end, format_results, parse_weights, qr_code_url, AbTest, Plan,
    Variant,
};
use linkbreakers::apis::configuration::Configuration;
use linkbreakers::models::GetTrafficSplitResultsResponse;
use serde_json::{json, Value};
use wiremock::matchers::{body_partial_json, method, path};
use wiremock::{Mock, MockServer, ResponseTemplate};

const LINK: &str = "11111111-1111-1111-1111-111111111111";
const ENTRY: &str = "22222222-2222-2222-2222-222222222222";
const REDIRECT_A: &str = "33333333-3333-3333-3333-333333333333";
const SPLIT: &str = "44444444-4444-4444-4444-444444444444";
const REDIRECT_B: &str = "55555555-5555-5555-5555-555555555555";

fn config(server: &MockServer) -> Configuration {
    let mut cfg = Configuration::new();
    cfg.base_path = server.uri();
    cfg.bearer_access_token = Some("test-token".into());
    cfg
}

fn plan() -> Plan {
    Plan {
        name: "Menu A/B test".into(),
        variants: vec![
            ("A".into(), 50, "https://example.com/short".into()),
            ("B".into(), 50, "https://example.com/long".into()),
        ],
    }
}

async fn mount_create(server: &MockServer) {
    Mock::given(method("POST"))
        .and(path("/v1/links"))
        .and(body_partial_json(json!({
            "destination": "https://example.com/short",
            "fallbackDestination": "https://example.com/short",
            "name": "Menu A/B test"
        })))
        .respond_with(ResponseTemplate::new(200).set_body_json(json!({
            "link": { "id": LINK, "shortlink": "abc123", "entrypoint": "https://linkbreak.ing/abc123" },
            "workflowSteps": [
                { "id": ENTRY, "eventAction": "EVENT_ACTION_LINK_VISIT" },
                { "id": REDIRECT_A, "eventAction": "EVENT_ACTION_CLIENT_REDIRECT" }
            ]
        })))
        .expect(1)
        .mount(server)
        .await;

    // The split goes in front of the existing redirect, sticky left unset.
    Mock::given(method("POST"))
        .and(path(format!("/v1/links/{LINK}/workflow-steps")))
        .and(body_partial_json(json!({
            "eventAction": "EVENT_ACTION_TRAFFIC_SPLIT",
            "insertBefore": REDIRECT_A,
            "payload": { "trafficSplit": { "variants": [
                { "label": "A", "weight": 50 },
                { "label": "B", "weight": 50 }
            ] } }
        })))
        .respond_with(ResponseTemplate::new(200).set_body_json(json!({
            "workflowStep": {
                "id": SPLIT,
                "eventAction": "EVENT_ACTION_TRAFFIC_SPLIT",
                "payload": { "trafficSplit": { "sticky": true, "variants": [
                    { "id": "var-a", "label": "A", "weight": 50 },
                    { "id": "var-b", "label": "B", "weight": 50 }
                ] } }
            }
        })))
        .expect(1)
        .mount(server)
        .await;

    Mock::given(method("POST"))
        .and(path(format!("/v1/links/{LINK}/workflow-steps")))
        .and(body_partial_json(json!({
            "eventAction": "EVENT_ACTION_CLIENT_REDIRECT",
            "payload": { "clientRedirect": { "destination": "https://example.com/long" } }
        })))
        .respond_with(ResponseTemplate::new(200).set_body_json(json!({
            "workflowStep": { "id": REDIRECT_B, "eventAction": "EVENT_ACTION_CLIENT_REDIRECT" }
        })))
        .expect(1)
        .mount(server)
        .await;

    for (branch, target) in [("var-a", REDIRECT_A), ("var-b", REDIRECT_B)] {
        Mock::given(method("PUT"))
            .and(path(format!(
                "/v1/links/{LINK}/workflow-steps/{SPLIT}/branches/{branch}/connection"
            )))
            .and(body_partial_json(json!({ "nextStepId": target })))
            .respond_with(ResponseTemplate::new(200).set_body_json(json!({})))
            .expect(1)
            .mount(server)
            .await;
    }
}

fn expected_test() -> AbTest {
    AbTest {
        link_id: LINK.into(),
        scan_url: "https://linkbreak.ing/abc123".into(),
        split_step_id: SPLIT.into(),
        variants: vec![
            Variant {
                id: "var-a".into(),
                label: "A".into(),
                weight: 50,
                destination: "https://example.com/short".into(),
                step_id: REDIRECT_A.into(),
            },
            Variant {
                id: "var-b".into(),
                label: "B".into(),
                weight: 50,
                destination: "https://example.com/long".into(),
                step_id: REDIRECT_B.into(),
            },
        ],
    }
}

#[tokio::test]
async fn create_inserts_the_split_and_connects_each_variant() {
    let server = MockServer::start().await;
    mount_create(&server).await;
    let test = create(&config(&server), &plan()).await.unwrap();
    assert_eq!(test, expected_test());
    // .expect(1) on every mock is checked when the server drops.
}

#[tokio::test]
async fn create_refuses_weights_that_do_not_add_up() {
    let server = MockServer::start().await;
    let mut bad = plan();
    bad.variants[1].1 = 40;
    let err = create(&config(&server), &bad).await.unwrap_err();
    assert!(err.to_string().contains("add up to 100"), "{err}");
    assert!(server.received_requests().await.unwrap().is_empty());
}

#[tokio::test]
async fn an_api_error_carries_the_api_explanation() {
    let server = MockServer::start().await;
    Mock::given(method("POST"))
        .and(path("/v1/links"))
        .respond_with(ResponseTemplate::new(403).set_body_json(json!({
            "code": 7, "codeType": "SCOPE_MISSING", "message": "this token lacks links:write"
        })))
        .mount(&server)
        .await;
    let err = create(&config(&server), &plan()).await.unwrap_err();
    assert!(
        err.to_string().contains("this token lacks links:write"),
        "{err}"
    );
}

#[tokio::test]
async fn end_sends_every_variant_back_with_its_id_and_next_step() {
    let server = MockServer::start().await;
    Mock::given(method("PATCH"))
        .and(path(format!("/v1/links/{LINK}/workflow-steps/{SPLIT}")))
        .and(body_partial_json(
            json!({ "payload": { "trafficSplit": { "variants": [
            { "id": "var-a", "label": "A", "weight": 0, "nextStepId": REDIRECT_A },
            { "id": "var-b", "label": "B", "weight": 100, "nextStepId": REDIRECT_B }
        ] } } }),
        ))
        .respond_with(ResponseTemplate::new(200).set_body_json(json!({})))
        .expect(1)
        .mount(&server)
        .await;

    let ended = end(&config(&server), &expected_test(), "b").await.unwrap();
    assert_eq!(ended.variants[0].weight, 0);
    assert_eq!(ended.variants[1].weight, 100);

    let requests = server.received_requests().await.unwrap();
    let body: Value = serde_json::from_slice(&requests[0].body).unwrap();
    assert!(
        body["payload"]["trafficSplit"].get("sticky").is_none(),
        "sticky must be left out so it keeps its setting"
    );
}

#[tokio::test]
async fn end_refuses_an_unknown_variant() {
    let server = MockServer::start().await;
    let err = end(&config(&server), &expected_test(), "C")
        .await
        .unwrap_err();
    assert!(err.to_string().contains("no variant"), "{err}");
}

#[tokio::test]
async fn waits_for_the_qr_code_then_downloads_it() {
    let server = MockServer::start().await;
    let signed = format!("{}/signed/qr.svg", server.uri());
    Mock::given(method("GET"))
        .and(path(format!("/v1/links/{LINK}")))
        .respond_with(ResponseTemplate::new(200).set_body_json(json!({ "link": { "id": LINK } })))
        .up_to_n_times(2)
        .mount(&server)
        .await;
    Mock::given(method("GET"))
        .and(path(format!("/v1/links/{LINK}")))
        .respond_with(
            ResponseTemplate::new(200)
                .set_body_json(json!({ "link": { "id": LINK, "qrcodeSignedUrl": signed } })),
        )
        .mount(&server)
        .await;
    Mock::given(method("GET"))
        .and(path("/signed/qr.svg"))
        .respond_with(
            ResponseTemplate::new(200)
                .insert_header("content-type", "image/svg+xml")
                .set_body_string("<svg/>"),
        )
        .mount(&server)
        .await;

    let cfg = config(&server);
    let url = qr_code_url(&cfg, LINK, 5, Duration::from_millis(10))
        .await
        .unwrap();
    assert_eq!(url, signed);
    let dir = tempfile::tempdir().unwrap();
    let name = download_qr_code(&cfg, &url, dir.path()).await.unwrap();
    assert_eq!(name, "qr-code.svg");
    assert_eq!(
        std::fs::read_to_string(dir.path().join(name)).unwrap(),
        "<svg/>"
    );
}

fn results(value: Value) -> GetTrafficSplitResultsResponse {
    serde_json::from_value(value).unwrap()
}

#[test]
fn results_say_when_there_is_not_enough_data() {
    let text = format_results(&results(json!({
        "variants": [
            { "variantId": "var-a", "label": "A", "weight": 50, "visits": 21, "visitors": 21, "visitorShare": 52.5 },
            { "variantId": "var-b", "label": "B", "weight": 50, "visits": 22, "visitors": 19, "visitorShare": 47.5 }
        ],
        "totalVisits": 43, "totalVisitors": 40, "automatedVisitsExcluded": 1,
        "enoughData": false, "minimumVisitorsPerVariant": 100, "sampleRatioMismatch": false, "sticky": true
    })));
    assert!(
        text.contains("A              50%   52.5%        21      21"),
        "{text}"
    );
    assert!(
        text.contains("Total: 40 visitors, 43 visits. Bots and link previews left out: 1."),
        "{text}"
    );
    assert!(
        text.contains("Not enough data yet: every variant needs 100 visitors."),
        "{text}"
    );
    assert!(!text.contains("Warning"), "{text}");
    assert!(
        !text.to_lowercase().contains("winner"),
        "results never name a winner"
    );
}

#[test]
fn results_warn_on_a_sample_ratio_mismatch_and_speak_of_visits_when_not_sticky() {
    let text = format_results(&results(json!({
        "variants": [
            { "label": "A", "weight": 50, "visits": 900, "visitors": 880, "visitorShare": 60.0 },
            { "label": "Old", "weight": 0, "visits": 600, "visitors": 590, "visitorShare": 40.0, "removed": true }
        ],
        "totalVisits": 1500, "totalVisitors": 1470,
        "enoughData": true, "minimumVisitorsPerVariant": 100, "sampleRatioMismatch": true, "sticky": false
    })));
    assert!(text.contains("Old (removed)"), "{text}");
    assert!(
        text.contains("Warning: the real split is further from the weights"),
        "{text}"
    );
    assert!(text.contains("Sticky is off"), "{text}");
    assert!(!text.contains("Not enough data"), "{text}");
}

#[test]
fn weights_parse_and_must_add_up_to_100() {
    assert_eq!(parse_weights("50/50").unwrap(), (50, 50));
    assert_eq!(parse_weights(" 90 / 10 ").unwrap(), (90, 10));
    assert!(parse_weights("60/50").is_err());
    assert!(parse_weights("50").is_err());
    assert!(parse_weights("-10/110").is_err());
}
