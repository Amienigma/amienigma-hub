package com.amienigma.hub.service;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

public final class Errors {
    private Errors() {}

    @ResponseStatus(HttpStatus.NOT_FOUND)
    public static class NotFound extends RuntimeException {
        public NotFound() { super("Not found"); }
    }

    @ResponseStatus(HttpStatus.FORBIDDEN)
    public static class Forbidden extends RuntimeException {
        public Forbidden(String m) { super(m); }
    }

    @ResponseStatus(HttpStatus.TOO_MANY_REQUESTS)
    public static class RateLimited extends RuntimeException {
        public RateLimited() { super("Slow down a little and try again in a minute."); }
    }

    /** A user-facing validation problem; the message is safe to show. */
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public static class Invalid extends RuntimeException {
        public Invalid(String m) { super(m); }
    }
}
