package com.amienigma.hub.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** Runs before the form-login filter and refuses POST /login while an account or IP is locked. */
public class LoginThrottleFilter extends OncePerRequestFilter {
    private final LoginThrottle throttle;

    public LoginThrottleFilter(LoginThrottle throttle) { this.throttle = throttle; }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        if ("POST".equals(req.getMethod()) && "/login".equals(req.getRequestURI().substring(req.getContextPath().length()))
                && throttle.isLocked(req.getParameter("username"), req.getRemoteAddr())) {
            res.sendRedirect(req.getContextPath() + "/login?locked");
            return;
        }
        chain.doFilter(req, res);
    }
}
