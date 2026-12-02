package com.amienigma.hub.service;

/** Normalises user text: strips control characters (keeps newlines/tabs in multiline) and trims. */
public final class Text {
    private Text() {}

    public static String clean(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length());
        s.codePoints().filter(c -> !Character.isISOControl(c) && c != 0x200B && c != 0x202E)
                .forEach(b::appendCodePoint);
        return b.toString().strip();
    }

    public static String cleanMultiline(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length());
        s.replace("\r\n", "\n").codePoints()
                .filter(c -> c == '\n' || c == '\t' || (!Character.isISOControl(c) && c != 0x202E))
                .forEach(b::appendCodePoint);
        return b.toString().strip();
    }
}
