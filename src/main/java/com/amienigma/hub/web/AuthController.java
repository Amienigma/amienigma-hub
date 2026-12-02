package com.amienigma.hub.web;

import com.amienigma.hub.security.HubPrincipal;
import com.amienigma.hub.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.DelegatingSecurityContextRepository;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class AuthController {
    private final UserService users;
    // Same pair Spring Security's own filters use: the session (now Spring Session JDBC) plus the current request.
    private final SecurityContextRepository contextRepo = new DelegatingSecurityContextRepository(
            new RequestAttributeSecurityContextRepository(), new HttpSessionSecurityContextRepository());

    public AuthController(UserService users) { this.users = users; }

    @GetMapping("/login")
    public String login(@AuthenticationPrincipal HubPrincipal p) {
        return p != null ? "redirect:/" : "login";
    }

    @GetMapping("/register")
    public String register(@AuthenticationPrincipal HubPrincipal p) {
        return p != null ? "redirect:/" : "register";
    }

    /** Creates the account and signs it in (new session id, so no fixation). */
    @PostMapping("/register")
    public String doRegister(@RequestParam String username, @RequestParam String email, @RequestParam String password,
                             @RequestParam String confirm, HttpServletRequest req, HttpServletResponse res) {
        if (!password.equals(confirm)) throw new com.amienigma.hub.service.Errors.Invalid("Passwords don't match.");
        var user = users.register(username, email, password, req.getRemoteAddr());
        var principal = new HubPrincipal(user, null);
        var auth = UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities());
        var ctx = SecurityContextHolder.createEmptyContext();
        ctx.setAuthentication(auth);
        SecurityContextHolder.setContext(ctx);
        req.getSession(true);
        req.changeSessionId();
        contextRepo.saveContext(ctx, req, res);
        return "redirect:/?welcome";
    }
}
