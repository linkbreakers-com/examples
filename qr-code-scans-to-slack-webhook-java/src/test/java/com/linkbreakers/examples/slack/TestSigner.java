package com.linkbreakers.examples.slack;

import java.nio.charset.StandardCharsets;
import java.security.PrivateKey;
import java.security.Signature;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/** Signs a request the way Linkbreakers signs a webhook delivery, with a test key. */
final class TestSigner {

    static final String KEY_ID = "test-key";

    private TestSigner() {
    }

    static Map<String, String> headers(PrivateKey key, String authority, String path, byte[] body,
                                       String event, String deliveryId, long created) throws Exception {
        String digest = "sha-256=:" + Base64.getEncoder().encodeToString(WebhookSignatureVerifier.sha256(body)) + ":";
        String agent = "\"https://linkbreakers.com\"";
        String params = "(\"@method\" \"@authority\" \"@path\" \"content-digest\" \"content-type\" "
                + "\"x-linkbreakers-event\" \"x-linkbreakers-delivery-id\" \"signature-agent\";key=\"sig1\")"
                + ";created=" + created + ";keyid=\"" + KEY_ID + "\";alg=\"ed25519\";expires=" + (created + 300)
                + ";nonce=\"abc\";tag=\"web-bot-auth\"";
        String base = String.join("\n",
                "\"@method\": POST",
                "\"@authority\": " + authority,
                "\"@path\": " + path,
                "\"content-digest\": " + digest,
                "\"content-type\": application/json",
                "\"x-linkbreakers-event\": " + event,
                "\"x-linkbreakers-delivery-id\": " + deliveryId,
                "\"signature-agent\";key=\"sig1\": " + agent,
                "\"@signature-params\": " + params);
        Signature signer = Signature.getInstance("Ed25519");
        signer.initSign(key);
        signer.update(base.getBytes(StandardCharsets.UTF_8));

        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Content-Type", "application/json");
        headers.put("Content-Digest", digest);
        headers.put("X-Linkbreakers-Event", event);
        headers.put("X-Linkbreakers-Delivery-ID", deliveryId);
        headers.put("Signature-Agent", "sig1=" + agent);
        headers.put("Signature-Input", "sig1=" + params);
        headers.put("Signature", "sig1=:" + Base64.getEncoder().encodeToString(signer.sign()) + ":");
        return headers;
    }
}
