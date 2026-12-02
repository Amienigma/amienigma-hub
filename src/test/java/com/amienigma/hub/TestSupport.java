package com.amienigma.hub;

import com.amienigma.hub.domain.Role;
import com.amienigma.hub.domain.User;
import com.amienigma.hub.repo.UserRepository;
import com.amienigma.hub.security.HubPrincipal;
import com.amienigma.hub.security.LoginThrottle;
import com.amienigma.hub.service.RateLimiter;
import com.amienigma.hub.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.concurrent.atomic.AtomicInteger;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class TestSupport {
    private static final AtomicInteger SEQ = new AtomicInteger();
    public static final String PW = "Neon-corridor-808";

    @Autowired protected MockMvc mvc;
    @Autowired protected UserService userService;
    @Autowired protected UserRepository users;
    @Autowired protected RateLimiter limiter;
    @Autowired protected LoginThrottle throttle;

    @BeforeEach
    void resetLimits() {
        limiter.reset();
        throttle.reset();
    }

    protected User newUser(String prefix) {
        int n = SEQ.incrementAndGet();
        return userService.register(prefix + n, prefix + n + "@example.com", PW, "10.0.0." + (n % 250));
    }

    protected User newMod(String prefix) {
        User u = newUser(prefix);
        u.role = Role.MOD;
        return users.save(u);
    }

    protected static RequestPostProcessor as(User u) {
        return user(new HubPrincipal(u, null));
    }
}
