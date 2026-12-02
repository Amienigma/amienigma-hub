package com.amienigma.hub.security;

import com.amienigma.hub.domain.Role;
import com.amienigma.hub.domain.User;
import com.amienigma.hub.repo.UserRepository;
import com.amienigma.hub.service.PasswordPolicy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * HUB_ADMIN_EMAIL promotes that account to ADMIN (now, or when it registers).
 * If HUB_ADMIN_USERNAME and HUB_ADMIN_PASSWORD are also set and no such account exists, it is created.
 */
@Component
@Order(1)
public class AdminBootstrap implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final String email, username, password;

    public AdminBootstrap(UserRepository users, PasswordEncoder encoder,
                          @Value("${hub.admin.email:}") String email,
                          @Value("${hub.admin.username:}") String username,
                          @Value("${hub.admin.password:}") String password) {
        this.users = users; this.encoder = encoder;
        this.email = email.trim(); this.username = username.trim(); this.password = password;
    }

    public boolean isAdminEmail(String e) {
        return !email.isBlank() && email.equalsIgnoreCase(e == null ? "" : e.trim());
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (email.isBlank()) return;
        var existing = users.findByEmailIgnoreCase(email);
        if (existing.isPresent()) {
            User u = existing.get();
            if (u.role != Role.ADMIN) { u.role = Role.ADMIN; users.save(u); }
            log.info("Admin bootstrap: account for configured admin email is ADMIN");
            return;
        }
        if (!username.isBlank() && !password.isBlank()) {
            var problem = PasswordPolicy.check(password, username);
            if (problem != null) { log.warn("Admin bootstrap skipped: HUB_ADMIN_PASSWORD {}", problem); return; }
            User u = new User();
            u.username = username; u.email = email; u.displayName = username;
            u.passwordHash = encoder.encode(password); u.role = Role.ADMIN;
            users.save(u);
            log.info("Admin bootstrap: created admin account '{}'", username);
        }
    }
}
