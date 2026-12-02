package com.amienigma.hub.service;

import java.util.Locale;
import java.util.Set;

/** Length first (NIST 800-63B style), plus a few cheap checks. Returns null when acceptable. */
public final class PasswordPolicy {
    private PasswordPolicy() {}

    private static final Set<String> COMMON = Set.of(
            "password123", "password1234", "qwertyuiop", "1234567890", "12345678910", "iloveyou123",
            "letmein123", "welcome123", "amienigma1", "amienigma123", "aliicide123", "nocturne123",
            "passw0rd123", "abc1234567", "qwerty12345", "football123", "monkey12345", "dragon12345");

    public static String check(String pw, String username) {
        if (pw == null || pw.length() < 10) return "must be at least 10 characters";
        if (pw.length() > 128) return "must be at most 128 characters";
        String lower = pw.toLowerCase(Locale.ROOT);
        if (COMMON.contains(lower)) return "is too common";
        if (username != null && !username.isBlank() && lower.contains(username.toLowerCase(Locale.ROOT)))
            return "must not contain your username";
        boolean letter = pw.chars().anyMatch(Character::isLetter);
        boolean other = pw.chars().anyMatch(c -> !Character.isLetter(c));
        if (pw.length() < 16 && !(letter && other))
            return "needs a letter and a number or symbol (or use 16+ characters)";
        if (pw.chars().distinct().count() < 5) return "is too repetitive";
        return null;
    }
}
