package com.amienigma.hub.security;

import com.amienigma.hub.repo.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** Ends the session of an account that was suspended or deleted after it signed in. */
public class AccountStateFilter extends OncePerRequestFilter {
    private final UserRepository users;

    public AccountStateFilter(UserRepository users) { this.users = users; }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest req) {
        String p = req.getServletPath();
        return p.startsWith("/css/") || p.startsWith("/js/") || p.startsWith("/wasm/") || p.startsWith("/icons/")
                || p.startsWith("/fonts/") || p.startsWith("/vendor/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof HubPrincipal p) {
            boolean ok = users.findById(p.getId()).map(u -> u.enabled).orElse(false);
            if (!ok) {
                SecurityContextHolder.clearContext();
                var session = req.getSession(false);
                if (session != null) session.invalidate();
                res.sendRedirect(req.getContextPath() + "/login?suspended");
                return;
            }
        }
        chain.doFilter(req, res);
    }
}
