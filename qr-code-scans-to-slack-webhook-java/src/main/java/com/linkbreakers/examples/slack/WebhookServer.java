package com.linkbreakers.examples.slack;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Receives Linkbreakers webhook deliveries on POST /linkbreakers, checks each one,
 * and posts a Slack message per scan.
 */
public final class WebhookServer {

    public static final String PATH = "/linkbreakers";

    private final WebhookSignatureVerifier verifier;
    private final SlackNotifier slack;
    private final String expectedWebhookId;
    // Retries carry the same delivery ID: remember the last ones so a retry is not posted twice.
    private final Set<String> delivered = Collections.newSetFromMap(new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
            return size() > 10_000;
        }
    });
    private HttpServer server;

    public WebhookServer(WebhookSignatureVerifier verifier, SlackNotifier slack, String expectedWebhookId) {
        this.verifier = verifier;
        this.slack = slack;
        this.expectedWebhookId = expectedWebhookId;
    }

    public void start(int port) throws IOException {
        server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext(PATH, this::handle);
        server.start();
    }

    public int port() {
        return server.getAddress().getPort();
    }

    public void stop() {
        server.stop(0);
    }

    private void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            if (!"POST".equals(exchange.getRequestMethod())) {
                respond(exchange, 405, "POST only");
                return;
            }
            byte[] body;
            try (InputStream in = exchange.getRequestBody()) {
                body = in.readAllBytes();
            }
            try {
                verifier.verify("POST", exchange.getRequestHeaders()::getFirst, body);
            } catch (WebhookSignatureVerifier.InvalidSignatureException e) {
                System.err.println("Refused a delivery: " + e.getMessage());
                respond(exchange, 401, "invalid signature");
                return;
            }

            JsonObject delivery = JsonParser.parseString(new String(body, StandardCharsets.UTF_8)).getAsJsonObject();
            String webhookId = delivery.getAsJsonObject("webhook").get("id").getAsString();
            if (expectedWebhookId != null && !expectedWebhookId.equals(webhookId)) {
                respond(exchange, 403, "not our webhook");
                return;
            }
            String deliveryId = exchange.getRequestHeaders().getFirst("X-Linkbreakers-Delivery-ID");
            synchronized (delivered) {
                if (delivered.contains(deliveryId)) {
                    respond(exchange, 200, "already delivered");
                    return;
                }
            }

            String event = exchange.getRequestHeaders().getFirst("X-Linkbreakers-Event");
            if (!"visit.entered".equals(event)) {
                respond(exchange, 200, "ignored " + event);
                return;
            }
            String text = ScanMessage.from(delivery);
            try {
                slack.post(text);
            } catch (IOException e) {
                System.err.println("Slack refused the message, Linkbreakers will retry: " + e.getMessage());
                respond(exchange, 502, "slack unavailable");
                return;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                respond(exchange, 503, "interrupted");
                return;
            }
            synchronized (delivered) {
                delivered.add(deliveryId);
            }
            System.out.println("Posted to Slack: " + text);
            respond(exchange, 200, "ok");
        }
    }

    private static void respond(HttpExchange exchange, int status, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
    }
}
