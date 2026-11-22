package com.linkbreakers.examples.slack;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** Turns a Linkbreakers webhook delivery into one line of Slack text. */
public final class ScanMessage {

    private ScanMessage() {
    }

    public static String from(JsonObject delivery) {
        JsonObject event = obj(obj(delivery, "data"), "event");
        JsonObject link = obj(event, "link");
        JsonObject device = obj(event, "device");

        String what = "CLICK".equals(str(event, "action")) ? "click" : "scan";
        String name = str(link, "name");
        String entrypoint = str(link, "entrypoint");
        String target = name != null ? "*" + name + "*" : "a link";
        if (entrypoint != null) {
            target += " (" + entrypoint.replaceFirst("^https?://", "") + ")";
        }

        List<String> details = new ArrayList<>();
        String place = join(str(device, "city"), str(device, "country"));
        if (place != null) {
            details.add(place);
        }
        String deviceType = str(device, "deviceType");
        String platform = str(device, "platformName");
        String browser = str(device, "browserName");
        String inApp = str(device, "inAppBrowser");
        if (platform != null) {
            details.add(platform + (deviceType != null ? " " + deviceType.toLowerCase() : ""));
        } else if (deviceType != null) {
            details.add(deviceType.toLowerCase());
        }
        if (inApp != null && !"NONE".equals(inApp)) {
            details.add("in the " + inApp.toLowerCase() + " app");
        } else if (browser != null) {
            details.add(browser);
        }
        String at = str(event, "scannedAt");
        if (at != null) {
            details.add(OffsetDateTime.parse(at).format(DateTimeFormatter.ofPattern("HH:mm:ss 'UTC'")));
        }

        String text = "New " + what + " of " + target;
        return details.isEmpty() ? text : text + ": " + String.join(" · ", details);
    }

    private static String join(String city, String country) {
        if (city == null) {
            return country;
        }
        return country == null ? city : city + ", " + country;
    }

    private static JsonObject obj(JsonObject parent, String name) {
        if (parent == null) {
            return null;
        }
        JsonElement e = parent.get(name);
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
    }

    private static String str(JsonObject parent, String name) {
        if (parent == null) {
            return null;
        }
        JsonElement e = parent.get(name);
        if (e == null || !e.isJsonPrimitive()) {
            return null;
        }
        String s = e.getAsString();
        return s.isBlank() ? null : s;
    }
}
