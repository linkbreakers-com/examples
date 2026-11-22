package com.linkbreakers.examples.slack;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class WebhookSignatureVerifierTest {

    private static final long NOW = 1_795_000_000L;
    private static final byte[] BODY = "{\"id\":\"d1\",\"type\":\"visit.entered\"}".getBytes(StandardCharsets.UTF_8);

    private KeyPair keys;
    private WebhookSignatureVerifier verifier;

    @BeforeEach
    void setUp() throws Exception {
        keys = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        verifier = verifier("https://hooks.example.com/linkbreakers", NOW);
    }

    private WebhookSignatureVerifier verifier(String url, long now) {
        return new WebhookSignatureVerifier(url,
                kid -> TestSigner.KEY_ID.equals(kid) ? keys.getPublic() : null,
                Clock.fixed(Instant.ofEpochSecond(now), ZoneOffset.UTC));
    }

    private Function<String, String> headers(byte[] body, long created) throws Exception {
        Map<String, String> h = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        h.putAll(TestSigner.headers(keys.getPrivate(), "hooks.example.com", "/linkbreakers", body,
                "visit.entered", "d1", created));
        return h::get;
    }

    @Test
    void acceptsASignedDelivery() throws Exception {
        Function<String, String> h = headers(BODY, NOW - 2);
        assertDoesNotThrow(() -> verifier.verify("POST", h, BODY));
    }

    @Test
    void refusesAChangedBody() throws Exception {
        Function<String, String> h = headers(BODY, NOW - 2);
        byte[] changed = "{\"id\":\"d1\",\"type\":\"visit.exited\"}".getBytes(StandardCharsets.UTF_8);
        assertThrows(WebhookSignatureVerifier.InvalidSignatureException.class, () -> verifier.verify("POST", h, changed));
    }

    @Test
    void refusesAnExpiredSignature() throws Exception {
        Function<String, String> h = headers(BODY, NOW - 301);
        assertThrows(WebhookSignatureVerifier.InvalidSignatureException.class, () -> verifier.verify("POST", h, BODY));
    }

    @Test
    void refusesADeliverySignedForAnotherEndpoint() throws Exception {
        Function<String, String> h = headers(BODY, NOW - 2);
        WebhookSignatureVerifier other = verifier("https://other.example.com/linkbreakers", NOW);
        assertThrows(WebhookSignatureVerifier.InvalidSignatureException.class, () -> other.verify("POST", h, BODY));
    }

    @Test
    void refusesAChangedEventHeader() throws Exception {
        Function<String, String> signed = headers(BODY, NOW - 2);
        Function<String, String> h = name -> name.equalsIgnoreCase("X-Linkbreakers-Event") ? "visit.exited" : signed.apply(name);
        assertThrows(WebhookSignatureVerifier.InvalidSignatureException.class, () -> verifier.verify("POST", h, BODY));
    }

    @Test
    void refusesAnUnknownKey() throws Exception {
        Function<String, String> signed = headers(BODY, NOW - 2);
        WebhookSignatureVerifier noKeys = new WebhookSignatureVerifier("https://hooks.example.com/linkbreakers",
                kid -> null, Clock.fixed(Instant.ofEpochSecond(NOW), ZoneOffset.UTC));
        assertThrows(WebhookSignatureVerifier.InvalidSignatureException.class, () -> noKeys.verify("POST", signed, BODY));
    }
}
