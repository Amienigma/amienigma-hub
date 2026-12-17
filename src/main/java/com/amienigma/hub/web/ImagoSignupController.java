package com.amienigma.hub.web;

import com.amienigma.hub.service.Errors;
import com.amienigma.hub.service.ImagoSignupService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * IMAGO release-alert sign-up. Anonymous POSTs from CDN-cached pages carry no CSRF token, so this one endpoint
 * is exempt from CSRF in SecurityConfig; it only ever adds an email to a write-only list. Abuse is limited per
 * client IP with a small in-memory sliding window.
 */
@RestController
public class ImagoSignupController {
    static final int MAX_PER_WINDOW = 5;
    static final Duration WINDOW = Duration.ofMinutes(10);
    private static final int MAX_TRACKED_IPS = 20_000;

    private final ImagoSignupService signups;
    private final ObjectMapper json;
    private final ConcurrentHashMap<String, Deque<Long>> hits = new ConcurrentHashMap<>();

    public ImagoSignupController(ImagoSignupService signups, ObjectMapper json) {
        this.signups = signups;
        this.json = json;
    }

    public record Signup(String email, String source) {}

    @PostMapping(value = "/api/imago-signup", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> jsonSignup(@RequestBody(required = false) String body, HttpServletRequest req) {
        String email = null, source = null;
        if (body != null && !body.isBlank()) {
            try {
                JsonNode n = json.readTree(body);
                if (n != null && n.isObject()) {
                    email = n.path("email").isTextual() ? n.get("email").asText() : null;
                    source = n.path("source").isTextual() ? n.get("source").asText() : null;
                }
            } catch (IOException e) {
                throw new Errors.Invalid("Please enter a valid email address.");
            }
        }
        return handle(email, source, req);
    }

    /** Plain HTML form fallback (no JavaScript). */
    @PostMapping(value = "/api/imago-signup", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public ResponseEntity<Map<String, Object>> formSignup(@RequestParam(required = false) String email,
                                                          @RequestParam(required = false) String source,
                                                          HttpServletRequest req) {
        return handle(email, source, req);
    }

    private ResponseEntity<Map<String, Object>> handle(String email, String source, HttpServletRequest req) {
        limit(clientIp(req));
        signups.subscribe(email, source);
        return ResponseEntity.ok()
                .header("Cache-Control", "private, no-store")
                .body(Map.of("ok", true, "message", ImagoSignupService.SUCCESS));
    }

    /** Admin-only count. Subscriber emails are never returned by any endpoint. */
    @GetMapping("/admin/imago-subscribers")
    public ResponseEntity<Map<String, Object>> count() {
        return ResponseEntity.ok().header("Cache-Control", "private, no-store").body(Map.of("count", signups.count()));
    }

    static String clientIp(HttpServletRequest req) {
        // Vercel sets x-forwarded-for; the left-most entry is the client.
        String xff = req.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) return xff.split(",")[0].trim();
        return req.getRemoteAddr() == null ? "unknown" : req.getRemoteAddr();
    }

    void limit(String ip) {
        long now = System.currentTimeMillis();
        if (hits.size() > MAX_TRACKED_IPS) hits.entrySet().removeIf(e -> {
            synchronized (e.getValue()) { return e.getValue().isEmpty() || e.getValue().peekLast() < now - WINDOW.toMillis(); }
        });
        Deque<Long> q = hits.computeIfAbsent(ip, k -> new ArrayDeque<>());
        synchronized (q) {
            while (!q.isEmpty() && q.peekFirst() < now - WINDOW.toMillis()) q.pollFirst();
            if (q.size() >= MAX_PER_WINDOW) throw new Errors.RateLimited();
            q.addLast(now);
        }
    }
}
