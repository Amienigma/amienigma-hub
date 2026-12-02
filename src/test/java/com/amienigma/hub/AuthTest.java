package com.amienigma.hub;

import com.amienigma.hub.domain.Role;
import com.amienigma.hub.service.PasswordPolicy;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AuthTest extends TestSupport {

    @Test
    void registerSignsYouInAndHashesPassword() throws Exception {
        mvc.perform(post("/register").with(csrf())
                        .param("username", "nightowl").param("email", "Night@Example.com")
                        .param("password", PW).param("confirm", PW))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/?welcome"))
                .andExpect(authenticated().withUsername("nightowl"));
        var u = users.findByUsernameIgnoreCase("nightowl").orElseThrow();
        assertThat(u.email).isEqualTo("night@example.com");
        assertThat(u.passwordHash).startsWith("$2").doesNotContain(PW);
        assertThat(u.role).isEqualTo(Role.USER);
    }

    @Test
    void registrationRequiresCsrf() throws Exception {
        mvc.perform(post("/register").param("username", "nocsrf").param("email", "n@example.com")
                        .param("password", PW).param("confirm", PW))
                .andExpect(status().isForbidden());
        assertThat(users.existsByUsernameIgnoreCase("nocsrf")).isFalse();
    }

    @Test
    void weakPasswordAndBadUsernameAreRejected() throws Exception {
        mvc.perform(post("/register").with(csrf()).param("username", "weakling").param("email", "w@example.com")
                        .param("password", "short1").param("confirm", "short1"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/register").with(csrf()).param("username", "<script>").param("email", "s@example.com")
                        .param("password", PW).param("confirm", PW))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/register").with(csrf()).param("username", "admin").param("email", "a@example.com")
                        .param("password", PW).param("confirm", PW))
                .andExpect(status().isBadRequest());
        assertThat(users.existsByUsernameIgnoreCase("weakling")).isFalse();
    }

    @Test
    void passwordPolicy() {
        assertThat(PasswordPolicy.check("short", "u")).isNotNull();
        assertThat(PasswordPolicy.check("onlyletterslong", "u")).isNotNull();
        assertThat(PasswordPolicy.check("password123", "u")).isNotNull();
        assertThat(PasswordPolicy.check("ghost-ghost-77", "ghost")).isNotNull();
        assertThat(PasswordPolicy.check("aaaaaaaaaaaaaaaaaaaa", "u")).isNotNull();
        assertThat(PasswordPolicy.check("Neon-corridor-808", "u")).isNull();
        assertThat(PasswordPolicy.check("a long passphrase only letters", "u")).isNull();
    }

    @Test
    void loginWithUsernameOrEmailAndLogout() throws Exception {
        var u = newUser("login");
        mvc.perform(formLogin("/login").user(u.username).password(PW)).andExpect(authenticated());
        mvc.perform(formLogin("/login").user(u.email).password(PW)).andExpect(authenticated());
        mvc.perform(formLogin("/login").user(u.username).password("wrong-password-1"))
                .andExpect(redirectedUrl("/login?error")).andExpect(unauthenticated());
        mvc.perform(post("/logout").with(csrf()).with(as(u))).andExpect(redirectedUrl("/?bye"));
    }

    @Test
    void loginIsThrottledAfterRepeatedFailures() throws Exception {
        var u = newUser("throttle");
        for (int i = 0; i < 5; i++) {
            mvc.perform(formLogin("/login").user(u.username).password("bad-guess-" + i)).andExpect(redirectedUrl("/login?error"));
        }
        // even the right password is refused while locked
        mvc.perform(formLogin("/login").user(u.username).password(PW))
                .andExpect(redirectedUrl("/login?locked")).andExpect(unauthenticated());
    }

    @Test
    void adminBootstrapEmailBecomesAdmin() throws Exception {
        mvc.perform(post("/register").with(csrf()).param("username", "theboss").param("email", "boss@example.com")
                .param("password", PW).param("confirm", PW)).andExpect(status().is3xxRedirection());
        assertThat(users.findByUsernameIgnoreCase("theboss").orElseThrow().role).isEqualTo(Role.ADMIN);
    }

    @Test
    void protectedPagesNeedSignInAndSecurityHeadersAreSet() throws Exception {
        mvc.perform(get("/messages")).andExpect(status().is3xxRedirection()).andExpect(redirectedUrlPattern("**/login"));
        mvc.perform(get("/settings")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Security-Policy", org.hamcrest.Matchers.containsString("script-src 'self' 'wasm-unsafe-eval'")))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }

    @Test
    void suspendedAccountsAreSignedOut() throws Exception {
        var u = newUser("susp");
        u.enabled = false;
        users.save(u);
        mvc.perform(get("/settings").with(as(u))).andExpect(redirectedUrl("/login?suspended"));
    }
}
