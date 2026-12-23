package com.amienigma.hub.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.http.HttpServletResponseWrapper;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * CDN caching for anonymous visitors on public, read-only pages.
 *
 * Anonymous GETs of public pages render the same HTML for everyone, but by default Spring Security marks every
 * response "no-cache, no-store" and the CSRF cookie repository adds an XSRF-TOKEN cookie, both of which stop
 * Vercel's CDN from caching. For those requests this filter:
 *  - tells the templates to leave out the CSRF meta tags (anonymous public pages have no POST forms, and the
 *    sign-in / register pages, which do, are never cached), so the deferred CSRF token is never loaded and no
 *    XSRF-TOKEN cookie is written;
 *  - after rendering, if the response is 200, still anonymous and carries no Set-Cookie, replaces the
 *    Cache-Control with "public, max-age=60, s-maxage=3600, stale-while-revalidate=86400".
 *
 * Everything else that the app renders dynamically (signed-in pages, POST/PUT/DELETE, /login, /register,
 * messages, moderation, errors, redirects, any response with Set-Cookie) gets "private, no-store".
 *
 * Signed-in requests never share the anonymous CDN entry: Vercel's CDN ignores request cookies in its cache key
 * and refuses to cache responses with "Vary: Cookie", so vercel.json adds the query marker
 * {@value #PRIVATE_MARKER} to requests carrying a SESSION / JSESSIONID cookie. The marker is part of the cache
 * key, and a request carrying it is always answered "private, no-store", so it is never stored.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class PublicPageCacheFilter extends OncePerRequestFilter {

    public static final String PUBLIC_CACHE = "public, max-age=300, s-maxage=86400, stale-while-revalidate=604800";
    public static final String COMMUNITY_CACHE = "public, max-age=60, s-maxage=3600, stale-while-revalidate=86400";
    public static final String NOT_FOUND_CACHE = "public, max-age=300, s-maxage=86400, stale-while-revalidate=604800";
    public static final String PRIVATE_CACHE = "private, no-store";
    /** Request attribute read by fragments.html: false = do not render (or load) the CSRF token. */
    public static final String CSRF_META_ATTR = "hub.csrfMeta";
    /** Query marker vercel.json appends to requests that carry a session cookie. */
    public static final String PRIVATE_MARKER = "__hub_private";
    /** Request attribute set by GlobalModel when the page was rendered for a signed-in user. */
    public static final String SIGNED_IN_ATTR = "hub.signedIn";

    private static final Pattern PUBLIC_PATH = Pattern.compile(
            "^/(?:|work|projects|consolidations|downloads|studio|apps|apps/[^/]+|aliicide-imago|nocturne|amienigma-ai|contact|topics|topics/[^/]+|archive|archive/[^/]+"
                    + "|projects/[^/]+|forum|forum/c/[^/]+|forum/t/[0-9]+|wall|polls|polls/[0-9]+|u/[^/]+|avatar/[^/]+|studio/?)$");

    private static final Pattern COMMUNITY_PATH = Pattern.compile("^/(?:forum(?:/.*)?|wall|polls(?:/[0-9]+)?|u/[^/]+|avatar/[^/]+)$");

    private static final Pattern STATIC_PATH = Pattern.compile(
            "^/(?:css|js|wasm|fonts|icons|vendor|arcade)/.*|^/(?:favicon\\.ico|manifest\\.webmanifest|sw\\.js|offline\\.html|robots\\.txt|sitemap\\.xml|3d80b0d114209f412b982bce986eb86e\\.txt)$");

    /** True for GET routes whose anonymous HTML is identical for every visitor and contains no CSRF token. */
    static boolean isPublicCacheablePath(String path) {
        if (path == null || !PUBLIC_PATH.matcher(path).matches()) return false;
        // Forms that need a CSRF token live under these.
        return !(path.endsWith("/new") || path.endsWith("/edit"));
    }

    static boolean isStaticPath(String path) {
        return path != null && STATIC_PATH.matcher(path).matches();
    }

    static boolean hasSessionCookie(HttpServletRequest req) {
        Cookie[] cookies = req.getCookies();
        if (cookies == null) return false;
        for (Cookie c : cookies) {
            if (("SESSION".equals(c.getName()) || "JSESSIONID".equals(c.getName()))
                    && c.getValue() != null && !c.getValue().isEmpty()) return true;
        }
        return false;
    }

    private static boolean isRead(HttpServletRequest req) {
        String m = req.getMethod().toUpperCase(Locale.ROOT);
        return m.equals("GET") || m.equals("HEAD");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String path = req.getServletPath();
        boolean candidate = isRead(req) && isPublicCacheablePath(path) && !hasSessionCookie(req)
                && req.getParameter(PRIVATE_MARKER) == null;
        if (candidate) req.setAttribute(CSRF_META_ATTR, Boolean.FALSE);

        CapturingResponse wrapped = new CapturingResponse(res, candidate);
        wrapped.request = req;
        try {
            chain.doFilter(req, wrapped);
        } finally {
            wrapped.decide(req, path, candidate);
        }
    }

    private static boolean isAnonymous() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        return a == null || !a.isAuthenticated() || a instanceof AnonymousAuthenticationToken;
    }

    /** Buffers header decisions until the outcome (status, auth, cookies) is known. */
    private static final class CapturingResponse extends HttpServletResponseWrapper {
        private final boolean candidate;
        private final List<String> setCookies = new ArrayList<>();
        private boolean decided;

        CapturingResponse(HttpServletResponse res, boolean candidate) {
            super(res);
            this.candidate = candidate;
        }

        /** Non-candidate dynamic responses are never CDN-cacheable, even if the container commits early (e.g. 403). */
        private String rewriteCache(String name, String value) {
            if (!candidate && "Cache-Control".equalsIgnoreCase(name) && request != null && !isStaticPath(request.getServletPath())) {
                return PRIVATE_CACHE;
            }
            return value;
        }

        private boolean suppress(String name, String value) {
            if (!"Set-Cookie".equalsIgnoreCase(name)) return false;
            setCookies.add(value == null ? "" : value);
            // On cacheable anonymous pages the CSRF cookie is not needed and would block CDN caching.
            return candidate && value != null && value.startsWith("XSRF-TOKEN=");
        }

        @Override
        public void addHeader(String name, String value) {
            if (suppress(name, value)) return;
            super.addHeader(name, rewriteCache(name, value));
        }

        @Override
        public void setHeader(String name, String value) {
            if ("Set-Cookie".equalsIgnoreCase(name)) {
                setCookies.removeIf(v -> true);
            }
            if (suppress(name, value)) return;
            super.setHeader(name, rewriteCache(name, value));
        }

        @Override
        public void addCookie(Cookie cookie) {
            setCookies.add(cookie.getName() + "=");
            if (candidate && "XSRF-TOKEN".equals(cookie.getName())) return;
            super.addCookie(cookie);
        }

        private HttpServletRequest request;

        @Override
        public void flushBuffer() throws IOException {
            if (request != null) decide(request, request.getServletPath(), candidate);
            super.flushBuffer();
        }

        @Override
        public ServletOutputStream getOutputStream() throws IOException {
            ServletOutputStream out = super.getOutputStream();
            return new ServletOutputStream() {
                private void before() { if (request != null) decide(request, request.getServletPath(), candidate); }
                @Override public boolean isReady() { return out.isReady(); }
                @Override public void setWriteListener(jakarta.servlet.WriteListener l) { out.setWriteListener(l); }
                @Override public void write(int b) throws IOException { before(); out.write(b); }
                @Override public void write(byte[] b, int off, int len) throws IOException { before(); out.write(b, off, len); }
                @Override public void flush() throws IOException { before(); out.flush(); }
                @Override public void close() throws IOException { before(); out.close(); }
            };
        }

        @Override
        public java.io.PrintWriter getWriter() throws IOException {
            String enc = getCharacterEncoding() == null ? "UTF-8" : getCharacterEncoding();
            return new java.io.PrintWriter(new java.io.OutputStreamWriter(getOutputStream(), enc)) {
                @Override public void flush() { try { getOutputStream(); } catch (IOException ignored) {} super.flush(); }
                @Override public void close() { try { getOutputStream(); } catch (IOException ignored) {} super.close(); }
            };
        }

        void decide(HttpServletRequest req, String path, boolean candidate) {
            if (decided) return;
            decided = true;
            HttpServletResponse raw = (HttpServletResponse) getResponse();
            if (isStaticPath(path)) { return; } // static assets keep their own long-lived public caching
            if (raw.isCommitted() && !candidate) return;

            boolean anonNoSession = !Boolean.TRUE.equals(req.getAttribute(SIGNED_IN_ATTR))
                    && isAnonymous()
                    && setCookies.isEmpty()
                    && !hasSessionCookie(req)
                    && req.getParameter(PRIVATE_MARKER) == null;
            boolean publicOk = candidate && getStatus() == HttpServletResponse.SC_OK && anonNoSession;
            boolean publicNotFound = isRead(req) && getStatus() == HttpServletResponse.SC_NOT_FOUND && anonNoSession;
            if (publicOk) {
                String cc = (path != null && COMMUNITY_PATH.matcher(path).matches()) ? COMMUNITY_CACHE : PUBLIC_CACHE;
                raw.setHeader("Cache-Control", cc);
                // Drop Spring Security's legacy "don't cache" hints.
                raw.setHeader("Pragma", "");
            } else if (publicNotFound) {
                raw.setHeader("Cache-Control", NOT_FOUND_CACHE);
                raw.setHeader("Pragma", "");
            } else {
                raw.setHeader("Cache-Control", PRIVATE_CACHE);
            }
        }
    }
}
