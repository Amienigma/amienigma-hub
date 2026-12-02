package com.amienigma.hub.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Template helper: ${@fmt.ago(t)}, ${@fmt.when(t)}. Times shown in hub.timezone (default America/Chicago). */
@Component("fmt")
public class Fmt {
    private final ZoneId zone;
    private final DateTimeFormatter full;

    public Fmt(@Value("${hub.timezone:America/Chicago}") String tz) {
        this.zone = ZoneId.of(tz);
        this.full = DateTimeFormatter.ofPattern("MMM d, yyyy · h:mm a z", Locale.US).withZone(zone);
    }

    public String when(Instant t) { return t == null ? "" : full.format(t); }

    public String iso(Instant t) { return t == null ? "" : t.toString(); }

    public String ago(Instant t) {
        if (t == null) return "";
        long s = Duration.between(t, Instant.now()).getSeconds();
        if (s < 45) return "just now";
        if (s < 3600) return (s / 60) + "m ago";
        if (s < 86400) return (s / 3600) + "h ago";
        if (s < 7 * 86400) return (s / 86400) + "d ago";
        return DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US).withZone(zone).format(t);
    }
}
