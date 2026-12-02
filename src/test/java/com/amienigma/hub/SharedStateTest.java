package com.amienigma.hub;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Sessions, login locks and rate limits live in the database, so a fresh instance sees them. */
class SharedStateTest extends TestSupport {
    @Autowired JdbcTemplate jdbc;

    private Cookie sessionCookie(MvcResult r) {
        Cookie c = r.getResponse().getCookie("SESSION");
        assertThat(c).as("Spring Session cookie").isNotNull();
        assertThat(c.isHttpOnly()).isTrue();
        return c;
    }

    @Test
    void signInIsStoredInTheSessionTableAndWorksFromTheCookieAlone() throws Exception {
        var u = newUser("jdbcsess");
        MvcResult login = mvc.perform(formLogin("/login").user(u.username).password(TestSupport.PW))
                .andExpect(redirectedUrl("/")).andReturn();
        Cookie cookie = sessionCookie(login);
        Integer rows = jdbc.queryForObject("select count(*) from spring_session where principal_name = ?", Integer.class, u.username);
        assertThat(rows).isEqualTo(1);

        // A brand-new request with only the cookie (no MockHttpSession) is signed in: the state came from the DB.
        mvc.perform(get("/settings").cookie(cookie)).andExpect(status().isOk());

        // Logout deletes the row and the cookie no longer signs anyone in.
        mvc.perform(post("/logout").cookie(cookie).with(csrf())).andExpect(redirectedUrl("/?bye"));
        assertThat(jdbc.queryForObject("select count(*) from spring_session where principal_name = ?", Integer.class, u.username)).isZero();
        mvc.perform(get("/settings").cookie(cookie)).andExpect(status().is3xxRedirection());
    }

    @Test
    void loginLockIsVisibleToEveryInstanceSharingTheDatabase() throws Exception {
        var u = newUser("lockshare");
        for (int i = 0; i < 5; i++) throttle.failure(u.username, "10.9.9.9");
        Integer rows = jdbc.queryForObject("select count(*) from login_bucket where bucket = ?", Integer.class, "u:" + u.username.toLowerCase());
        assertThat(rows).isEqualTo(1);
        var otherInstance = new com.amienigma.hub.security.LoginThrottle(jdbc,
                new org.springframework.transaction.support.TransactionTemplate(
                        new org.springframework.jdbc.datasource.DataSourceTransactionManager(jdbc.getDataSource())));
        assertThat(otherInstance.isLocked(u.username.toUpperCase(), "10.1.1.1")).isTrue();
        mvc.perform(formLogin("/login").user(u.username).password(TestSupport.PW)).andExpect(redirectedUrl("/login?locked"));
    }
}
