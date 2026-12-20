package com.amienigma.hub.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Canonical URLs on this hub have no trailing slash. A request for {@code /downloads/} (or any other
 * path that ends in {@code /}) is permanently redirected to the slashless form before Spring Security
 * runs, so a public page is never treated as an unknown authenticated route.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TrailingSlashRedirectFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String path = pathWithinApplication(req);
        if (path.length() > 1 && path.endsWith("/")) {
            String target = path.substring(0, path.length() - 1);
            String query = req.getQueryString();
            if (query != null && !query.isEmpty()) target = target + "?" + query;
            res.setStatus(HttpStatus.PERMANENT_REDIRECT.value());
            res.setHeader(HttpHeaders.LOCATION, target);
            return;
        }
        chain.doFilter(req, res);
    }

    static String pathWithinApplication(HttpServletRequest req) {
        String uri = req.getRequestURI();
        String ctx = req.getContextPath();
        if (uri != null && ctx != null && !ctx.isEmpty() && uri.startsWith(ctx)) {
            uri = uri.substring(ctx.length());
        }
        return uri == null || uri.isEmpty() ? "/" : uri;
    }
}
