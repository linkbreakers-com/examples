package com.linkbreakers.examples.slack;

import com.linkbreakers.ApiClient;
import com.linkbreakers.ApiException;
import com.linkbreakers.api.LinksApi;
import com.linkbreakers.api.WebhooksApi;
import com.linkbreakers.auth.HttpBearerAuth;
import com.linkbreakers.model.CreateLinkRequest;
import com.linkbreakers.model.CreateWebhookRequest;
import com.linkbreakers.model.Link;
import com.linkbreakers.model.Webhook;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/**
 * setup   creates a dynamic QR code and a webhook that fires when it is scanned
 * serve   receives the webhook, verifies it, and posts each scan to Slack
 * cleanup deletes the webhook and the QR code that setup created
 */
public final class App {

    static final Path IDS_FILE = Path.of("linkbreakers-ids.properties");

    public static void main(String[] args) throws Exception {
        Map<String, String> env = loadEnv(Path.of(".env"));
        String command = args.length > 0 ? args[0] : "";
        try {
            switch (command) {
                case "setup" -> setup(env, args);
                case "serve" -> serve(env);
                case "cleanup" -> cleanup(env);
                default -> {
                    System.err.println("Usage: setup <destination-url> [name] | serve | cleanup");
                    System.exit(2);
                }
            }
        } catch (ApiException e) {
            System.err.println("Linkbreakers API error " + e.getCode() + ": " + e.getResponseBody());
            System.exit(1);
        }
    }

    static void setup(Map<String, String> env, String[] args) throws ApiException, IOException, InterruptedException {
        if (args.length < 2) {
            throw new IllegalArgumentException("Usage: setup <destination-url> [name]");
        }
        String destination = args[1];
        String name = args.length > 2 ? args[2] : "Scans to Slack";
        String webhookUrl = webhookUrl(env);
        ApiClient client = client(env);

        Link link = new LinksApi(client).linksServiceCreate(
                new CreateLinkRequest().destination(destination).name(name).addTagsItem("slack-alerts"),
                null).getLink();

        Webhook webhook = new WebhooksApi(client).webhooksServiceCreate(
                new CreateWebhookRequest()
                        .name("Scans to Slack: " + name)
                        .endpointUrl(webhookUrl)
                        .linkId(link.getId())
                        .addTriggersItem(CreateWebhookRequest.TriggersEnum.KIND_ENTRY),
                null).getWebhook();

        Properties ids = new Properties();
        ids.setProperty("link_id", link.getId());
        ids.setProperty("webhook_id", webhook.getId());
        try (OutputStream out = Files.newOutputStream(IDS_FILE)) {
            ids.store(out, "Created by setup; cleanup deletes them");
        }

        String svg = downloadQrCode(new LinksApi(client), link.getId(), Path.of("qr-code.svg"));
        System.out.println("QR code   " + (svg != null ? svg : "not drawn after 30 s; the scan URL below works anyway"));
        System.out.println("Scan URL  https://linkbreak.ing/" + link.getShortlink() + "?lbsrc=qrcode");
        System.out.println("Opens     " + destination);
        System.out.println("Webhook   " + webhook.getId() + " -> " + webhookUrl + " (" + webhook.getStatus() + ")");
        System.out.println("Link      " + link.getId());
        System.out.println();
        System.out.println("Ids saved in " + IDS_FILE + ". Now run: mvn -q compile exec:java -Dexec.args=serve");
    }

    static void serve(Map<String, String> env) throws IOException {
        String slackUrl = require(env, "SLACK_WEBHOOK_URL");
        String webhookUrl = webhookUrl(env);
        int port = Integer.parseInt(env.getOrDefault("PORT", "8080"));
        String webhookId = env.get("LINKBREAKERS_WEBHOOK_ID");
        if (webhookId == null && Files.exists(IDS_FILE)) {
            webhookId = readIds().getProperty("webhook_id");
        }

        WebhookServer server = new WebhookServer(new WebhookSignatureVerifier(webhookUrl), new SlackNotifier(slackUrl), webhookId);
        server.start(port);
        System.out.println("Listening on http://localhost:" + port + WebhookServer.PATH
                + ", verifying deliveries signed for " + webhookUrl
                + (webhookId != null ? " from webhook " + webhookId : ""));
    }

    static void cleanup(Map<String, String> env) throws ApiException, IOException {
        Properties ids = readIds();
        ApiClient client = client(env);
        new WebhooksApi(client).webhooksServiceDelete(ids.getProperty("webhook_id"));
        System.out.println("Deleted webhook " + ids.getProperty("webhook_id"));
        new LinksApi(client).linksServiceDelete(ids.getProperty("link_id"));
        System.out.println("Deleted link    " + ids.getProperty("link_id"));
        Files.delete(IDS_FILE);
    }

    /** The QR code is drawn in the background after the link is created: ask until its signed URL is there. */
    static String downloadQrCode(LinksApi links, String linkId, Path target) throws ApiException, IOException, InterruptedException {
        for (int attempt = 0; attempt < 15; attempt++) {
            String url = links.linksServiceGet(linkId, List.of("qrcodeSignedUrl")).getLink().getQrcodeSignedUrl();
            if (url != null && !url.isEmpty()) {
                HttpResponse<InputStream> response = HttpClient.newHttpClient().send(
                        HttpRequest.newBuilder(URI.create(url)).GET().build(), HttpResponse.BodyHandlers.ofInputStream());
                try (InputStream in = response.body()) {
                    Files.copy(in, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
                return target.toString();
            }
            Thread.sleep(2000);
        }
        return null;
    }

    static ApiClient client(Map<String, String> env) {
        ApiClient client = new ApiClient();
        client.setBasePath(env.getOrDefault("LINKBREAKERS_API_URL", "https://api.linkbreakers.com"));
        ((HttpBearerAuth) client.getAuthentication("bearerAuth")).setBearerToken(require(env, "LINKBREAKERS_TOKEN"));
        return client;
    }

    /** The URL Linkbreakers posts to: your public base URL plus /linkbreakers. */
    static String webhookUrl(Map<String, String> env) {
        String base = require(env, "PUBLIC_URL");
        return base.replaceAll("/+$", "") + WebhookServer.PATH;
    }

    private static Properties readIds() throws IOException {
        if (!Files.exists(IDS_FILE)) {
            throw new IllegalStateException(IDS_FILE + " not found: run setup first");
        }
        Properties ids = new Properties();
        try (InputStream in = Files.newInputStream(IDS_FILE)) {
            ids.load(in);
        }
        return ids;
    }

    private static String require(Map<String, String> env, String name) {
        String value = env.get(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(name + " is not set: add it to .env (see .env.example)");
        }
        return value;
    }

    /** The environment, with KEY=value lines from .env filling what it does not set. */
    static Map<String, String> loadEnv(Path file) throws IOException {
        Map<String, String> env = new HashMap<>();
        if (Files.exists(file)) {
            for (String line : Files.readAllLines(file)) {
                line = line.trim();
                int eq = line.indexOf('=');
                if (line.isEmpty() || line.startsWith("#") || eq < 1) {
                    continue;
                }
                String value = line.substring(eq + 1).trim();
                if (!value.isEmpty()) {
                    env.put(line.substring(0, eq).trim(), value);
                }
            }
        }
        env.putAll(System.getenv());
        return env;
    }
}
