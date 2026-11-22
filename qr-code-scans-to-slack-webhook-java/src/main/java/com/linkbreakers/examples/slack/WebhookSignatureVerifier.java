package com.linkbreakers.examples.slack;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Verifies the HTTP Message Signature (RFC 9421, Web Bot Auth profile, Ed25519)
 * that Linkbreakers puts on every webhook delivery, as documented at
 * https://linkbreakers.com/help/article/verify-webhook-signatures
 */
public final class WebhookSignatureVerifier {

    public static final String DIRECTORY_URL =
            "https://linkbreakers.com/.well-known/http-message-signatures-directory";

    /** Thrown when a delivery must not be trusted. */
    public static final class InvalidSignatureException extends Exception {
        public InvalidSignatureException(String message) {
            super(message);
        }
    }

    private static final Pattern INPUT = Pattern.compile("^sig1=(\\((.*?)\\)(.*))$");
    private static final Pattern PARAM = Pattern.compile(";(\\w+)=(\"[^\"]*\"|\\d+)");
    private static final Pattern SIGNATURE = Pattern.compile("^sig1=:(.*):$");
    // An Ed25519 SubjectPublicKeyInfo is this fixed DER prefix followed by the 32-byte key.
    private static final byte[] ED25519_SPKI_PREFIX = {
            0x30, 0x2a, 0x30, 0x05, 0x06, 0x03, 0x2b, 0x65, 0x70, 0x03, 0x21, 0x00};

    private final String authority;
    private final String path;
    private final Function<String, PublicKey> keyLookup;
    private final Clock clock;

    /**
     * @param webhookUrl the endpoint URL registered in Linkbreakers. The signature
     *                   covers its host and path, so use it rather than what the
     *                   server sees behind a proxy or tunnel.
     */
    public WebhookSignatureVerifier(String webhookUrl) {
        this(webhookUrl, new KeyDirectory(DIRECTORY_URL)::key, Clock.systemUTC());
    }

    WebhookSignatureVerifier(String webhookUrl, Function<String, PublicKey> keyLookup, Clock clock) {
        URI uri = URI.create(webhookUrl);
        int port = uri.getPort();
        boolean defaultPort = port == -1
                || ("https".equals(uri.getScheme()) && port == 443)
                || ("http".equals(uri.getScheme()) && port == 80);
        this.authority = uri.getHost().toLowerCase() + (defaultPort ? "" : ":" + port);
        this.path = uri.getRawPath() == null || uri.getRawPath().isEmpty() ? "/" : uri.getRawPath();
        this.keyLookup = keyLookup;
        this.clock = clock;
    }

    /**
     * @param method  the request method
     * @param header  reads a request header by name, case-insensitively, null when absent
     * @param rawBody the body exactly as received, before any JSON parsing
     */
    public void verify(String method, Function<String, String> header, byte[] rawBody)
            throws InvalidSignatureException {
        String digest = "sha-256=:" + Base64.getEncoder().encodeToString(sha256(rawBody)) + ":";
        if (!digest.equals(header.apply("Content-Digest"))) {
            throw new InvalidSignatureException("body does not match Content-Digest");
        }

        Matcher input = INPUT.matcher(required(header, "Signature-Input"));
        if (!input.matches()) {
            throw new InvalidSignatureException("no sig1 in Signature-Input");
        }
        String signatureParams = input.group(1);
        String[] components = input.group(2).split(" ");
        Map<String, String> params = new HashMap<>();
        Matcher p = PARAM.matcher(input.group(3));
        while (p.find()) {
            params.put(p.group(1), p.group(2).replace("\"", ""));
        }

        long now = clock.instant().getEpochSecond();
        if (!"web-bot-auth".equals(params.get("tag")) || !"ed25519".equals(params.get("alg"))) {
            throw new InvalidSignatureException("unexpected tag or alg");
        }
        if (!params.containsKey("created") || !params.containsKey("expires")
                || Long.parseLong(params.get("expires")) < now
                || Long.parseLong(params.get("created")) > now + 60) {
            throw new InvalidSignatureException("outside the signature window");
        }

        List<String> lines = new ArrayList<>();
        for (String component : components) {
            lines.add(component + ": " + componentValue(component, method, header));
        }
        lines.add("\"@signature-params\": " + signatureParams);
        byte[] base = String.join("\n", lines).getBytes(StandardCharsets.UTF_8);

        Matcher sig = SIGNATURE.matcher(required(header, "Signature"));
        if (!sig.matches()) {
            throw new InvalidSignatureException("no sig1 in Signature");
        }
        PublicKey key = keyLookup.apply(params.get("keyid"));
        if (key == null) {
            throw new InvalidSignatureException("unknown keyid " + params.get("keyid"));
        }
        try {
            Signature ed25519 = Signature.getInstance("Ed25519");
            ed25519.initVerify(key);
            ed25519.update(base);
            if (!ed25519.verify(Base64.getDecoder().decode(sig.group(1)))) {
                throw new InvalidSignatureException("signature does not verify");
            }
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new InvalidSignatureException("signature does not verify: " + e.getMessage());
        }
    }

    private String componentValue(String component, String method, Function<String, String> header)
            throws InvalidSignatureException {
        switch (component) {
            case "\"@method\"":
                return method.toUpperCase();
            case "\"@authority\"":
                return authority;
            case "\"@path\"":
                return path;
            case "\"signature-agent\";key=\"sig1\"": {
                String agent = required(header, "Signature-Agent");
                if (!agent.startsWith("sig1=")) {
                    throw new InvalidSignatureException("no sig1 in Signature-Agent");
                }
                return agent.substring("sig1=".length());
            }
            default:
                if (component.startsWith("\"@") || component.contains(";")) {
                    throw new InvalidSignatureException("unsupported component " + component);
                }
                return required(header, component.replace("\"", "")).trim();
        }
    }

    private static String required(Function<String, String> header, String name)
            throws InvalidSignatureException {
        String value = header.apply(name);
        if (value == null) {
            throw new InvalidSignatureException("missing header " + name);
        }
        return value;
    }

    static byte[] sha256(byte[] data) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(data);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    static PublicKey ed25519Key(byte[] raw) throws GeneralSecurityException {
        byte[] spki = new byte[ED25519_SPKI_PREFIX.length + raw.length];
        System.arraycopy(ED25519_SPKI_PREFIX, 0, spki, 0, ED25519_SPKI_PREFIX.length);
        System.arraycopy(raw, 0, spki, ED25519_SPKI_PREFIX.length, raw.length);
        return KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(spki));
    }

    /**
     * The public keys Linkbreakers publishes, cached, and fetched again only when
     * a keyid is unknown: that is how a key rotation reaches the receiver.
     */
    static final class KeyDirectory {
        private final String url;
        private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        private final Map<String, PublicKey> keys = new ConcurrentHashMap<>();
        private volatile long lastReload;

        KeyDirectory(String url) {
            this.url = url;
        }

        PublicKey key(String kid) {
            if (kid != null && !keys.containsKey(kid)) {
                reload();
            }
            return kid == null ? null : keys.get(kid);
        }

        private synchronized void reload() {
            // An unknown keyid in a forged request must not make us fetch the directory on every call.
            if (System.currentTimeMillis() - lastReload < 60_000 && !keys.isEmpty()) {
                return;
            }
            lastReload = System.currentTimeMillis();
            try {
                HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                        .header("User-Agent", "linkbreakers-webhook-verifier-java/1.0")
                        .timeout(Duration.ofSeconds(10))
                        .GET().build();
                HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() != 200) {
                    return;
                }
                for (JsonElement jwk : JsonParser.parseString(response.body()).getAsJsonObject().getAsJsonArray("keys")) {
                    String kid = jwk.getAsJsonObject().get("kid").getAsString();
                    byte[] x = Base64.getUrlDecoder().decode(jwk.getAsJsonObject().get("x").getAsString());
                    keys.put(kid, ed25519Key(x));
                }
            } catch (Exception e) {
                System.err.println("Could not load the Linkbreakers key directory: " + e.getMessage());
            }
        }
    }
}
