package com.amienigma.hub.service;

import com.amienigma.hub.domain.ImagoSubscriber;
import com.amienigma.hub.repo.ImagoSubscriberRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Validates and stores IMAGO release-alert sign-ups. Duplicates are accepted silently (same success message). */
@Service
public class ImagoSignupService {
    public static final String SUCCESS = "You're on the IMAGO release list.";

    // Strict, pragmatic format: dot-atom local part, dotted domain with a 2+ letter TLD, max 254 chars overall.
    private static final Pattern EMAIL = Pattern.compile(
            "^[a-z0-9!#$%&'*+/=?^_`{|}~-]+(?:\\.[a-z0-9!#$%&'*+/=?^_`{|}~-]+)*"
                    + "@(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}$");
    private static final Set<String> SOURCES = Set.of("home", "aliicide-imago", "contact");

    private final ImagoSubscriberRepository repo;

    public ImagoSignupService(ImagoSubscriberRepository repo) { this.repo = repo; }

    public static String normalize(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    public static boolean validEmail(String normalized) {
        if (normalized.isEmpty() || normalized.length() > 254) return false;
        int at = normalized.indexOf('@');
        if (at < 1 || at > 64) return false;
        return EMAIL.matcher(normalized).matches();
    }

    static String normalizeSource(String source) {
        String s = source == null ? "" : source.trim().toLowerCase(Locale.ROOT);
        return SOURCES.contains(s) ? s : "other";
    }

    /** @return true if a new subscriber was stored, false if the email was already on the list. */
    public boolean subscribe(String email, String source) {
        String e = normalize(email);
        if (!validEmail(e)) throw new Errors.Invalid("Please enter a valid email address.");
        if (repo.existsByEmail(e)) return false;
        try {
            repo.saveAndFlush(new ImagoSubscriber(e, normalizeSource(source)));
            return true;
        } catch (DataIntegrityViolationException raced) {
            return false; // another request stored the same email first
        }
    }

    public long count() { return repo.count(); }
}
