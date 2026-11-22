package com.linkbreakers.examples.slack;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The whole receiver, with a local stand-in for Slack: nothing leaves the machine. */
class WebhookServerTest {

    private static final String WEBHOOK_URL = "https://hooks.example.com/linkbreakers";
    private static final String WEBHOOK_ID = "8f0e3c1a-5b7d-4e2f-9a61-0c4b2d7e9f13";

    private final List<String> slackMessages = new CopyOnWriteArrayList<>();
    private HttpServer slackStub;
    private WebhookServer server;
    private KeyPair keys;
    private byte[] body;

    @BeforeEach
    void setUp() throws Exception {
        slackStub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        slackStub.createContext("/services/T000/B000/XXXX", exchange -> {
            try (exchange; InputStream in = exchange.getRequestBody()) {
                slackMessages.add(new String(in.readAllBytes(), StandardCharsets.UTF_8));
                exchange.sendResponseHeaders(200, 2);
                exchange.getResponseBody().write("ok".getBytes(StandardCharsets.UTF_8));
            }
        });
        slackStub.start();

        keys = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        WebhookSignatureVerifier verifier = new WebhookSignatureVerifier(WEBHOOK_URL,
                kid -> TestSigner.KEY_ID.equals(kid) ? keys.getPublic() : null, Clock.systemUTC());
        SlackNotifier slack = new SlackNotifier("http://127.0.0.1:" + slackStub.getAddress().getPort() + "/services/T000/B000/XXXX");
        server = new WebhookServer(verifier, slack, WEBHOOK_ID);
        server.start(0);

        try (InputStream in = getClass().getResourceAsStream("/visit-entered.json")) {
            body = in.readAllBytes();
        }
    }

    @AfterEach
    void tearDown() {
        server.stop();
        slackStub.stop(0);
    }

    private int deliver(byte[] payload, Map<String, String> headers) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + "/linkbreakers"))
                .POST(HttpRequest.BodyPublishers.ofByteArray(payload));
        headers.forEach(request::header);
        return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    private Map<String, String> signed(byte[] payload, String deliveryId) throws Exception {
        return TestSigner.headers(keys.getPrivate(), "hooks.example.com", "/linkbreakers", payload,
                "visit.entered", deliveryId, System.currentTimeMillis() / 1000);
    }

    @Test
    void postsOneSlackMessagePerScan() throws Exception {
        assertEquals(200, deliver(body, signed(body, "d-1")));
        assertEquals(1, slackMessages.size());
        assertEquals("{\"text\":\"New scan of *Spring menu* (linkbreak.ing/Xk3_9mPqa): Lyon, FR · iOS mobile · Safari · 12:14:05 UTC\"}",
                slackMessages.get(0));
    }

    @Test
    void aRetryIsNotPostedTwice() throws Exception {
        assertEquals(200, deliver(body, signed(body, "d-2")));
        assertEquals(200, deliver(body, signed(body, "d-2")));
        assertEquals(1, slackMessages.size());
    }

    @Test
    void anUnsignedRequestNeverReachesSlack() throws Exception {
        assertEquals(401, deliver(body, Map.of("Content-Type", "application/json", "X-Linkbreakers-Event", "visit.entered")));
        assertEquals(0, slackMessages.size());
    }

    @Test
    void anotherWebhookIsRefused() throws Exception {
        byte[] other = new String(body, StandardCharsets.UTF_8).replace(WEBHOOK_ID, "00000000-0000-0000-0000-000000000000")
                .getBytes(StandardCharsets.UTF_8);
        assertEquals(403, deliver(other, signed(other, "d-3")));
        assertEquals(0, slackMessages.size());
    }
}
