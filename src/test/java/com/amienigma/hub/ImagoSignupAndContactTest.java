package com.amienigma.hub;

import com.amienigma.hub.repo.ImagoSubscriberRepository;
import com.amienigma.hub.service.ImagoSignupService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ImagoSignupAndContactTest extends TestSupport {
    @Autowired ImagoSubscriberRepository subscribers;

    @Test
    void jsonSignupWorksWithoutCsrfStoresNormalizedEmailAndIsDuplicateSafe() throws Exception {
        mvc.perform(post("/api/imago-signup").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"  Fan.One@Example.COM \",\"source\":\"home\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true))
                .andExpect(jsonPath("$.message").value("You're on the IMAGO release list."));
        var saved = subscribers.findAll().stream().filter(s -> s.email.equals("fan.one@example.com")).toList();
        assertThat(saved).hasSize(1);
        assertThat(saved.get(0).source).isEqualTo("home");

        // Duplicate (different case) gets the same success and does not add a row.
        mvc.perform(post("/api/imago-signup").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"fan.one@example.com\",\"source\":\"contact\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("You're on the IMAGO release list."))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("fan.one"))));
        assertThat(subscribers.findAll().stream().filter(s -> s.email.equals("fan.one@example.com")).count()).isEqualTo(1);
    }

    @Test
    void formEncodedSignupWorksAndInvalidEmailsAreRejected() throws Exception {
        mvc.perform(post("/api/imago-signup").contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("email", "form.two@example.org").param("source", "aliicide-imago"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true));
        assertThat(subscribers.existsByEmail("form.two@example.org")).isTrue();

        long before = subscribers.count();
        for (String bad : new String[]{"", "not-an-email", "a@b", "a@@example.com", "a b@example.com", "a..b@example.com",
                ".a@example.com", "a@-example.com", "a@example.c", "<script>@example.com"}) {
            mvc.perform(post("/api/imago-signup").contentType(MediaType.APPLICATION_JSON)
                            .header("X-Forwarded-For", "203.0.113." + Math.abs(bad.hashCode() % 200))
                            .content("{\"email\":" + new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(bad) + "}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").exists());
        }
        mvc.perform(post("/api/imago-signup").contentType(MediaType.APPLICATION_JSON).header("X-Forwarded-For", "203.0.113.250")
                        .content("not json"))
                .andExpect(status().isBadRequest());
        assertThat(subscribers.count()).isEqualTo(before);
    }

    @Test
    void signupIsRateLimitedPerIp() throws Exception {
        for (int i = 0; i < 5; i++) {
            mvc.perform(post("/api/imago-signup").contentType(MediaType.APPLICATION_JSON).header("X-Forwarded-For", "198.51.100.7")
                    .content("{\"email\":\"rl" + i + "@example.com\"}")).andExpect(status().isOk());
        }
        mvc.perform(post("/api/imago-signup").contentType(MediaType.APPLICATION_JSON).header("X-Forwarded-For", "198.51.100.7")
                        .content("{\"email\":\"rl9@example.com\"}"))
                .andExpect(status().isTooManyRequests());
        assertThat(subscribers.existsByEmail("rl9@example.com")).isFalse();
    }

    @Test
    void subscriberCountIsAdminOnlyAndEmailsAreNeverListed() throws Exception {
        mvc.perform(get("/admin/imago-subscribers")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/admin/imago-subscribers").with(user("someone").roles("USER"))).andExpect(status().isForbidden());
        mvc.perform(get("/admin/imago-subscribers").with(user("boss").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").isNumber())
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("@"))));
    }

    @Test
    void signupFormsJsonLdAndContactPageAreOnThePublicPages() throws Exception {
        for (String p : new String[]{"/", "/aliicide-imago", "/contact"}) {
            mvc.perform(get(p)).andExpect(status().isOk())
                    .andExpect(content().string(containsString("class=\"imago-signup\"")))
                    .andExpect(content().string(containsString("action=\"/api/imago-signup\"")))
                    .andExpect(content().string(containsString("application/ld+json")))
                    .andExpect(content().string(containsString("\"mailto:theoriginalenigmastudios@gmail.com\"")))
                    .andExpect(content().string(containsString("href=\"/contact\"")))
                    .andExpect(content().string(containsString("/_vercel/insights/script.js")));
        }
        mvc.perform(get("/contact")).andExpect(status().isOk())
                .andExpect(content().string(containsString("<link rel=\"canonical\" href=\"https://amienigma.com/contact\"")))
                .andExpect(content().string(containsString("Dallas, TX. Roots in Florida.")))
                .andExpect(content().string(containsString("continued by amienigma")))
                .andExpect(content().string(containsString("https://www.threads.com/@amienigma")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("dixonaaron28"))));
        mvc.perform(get("/sitemap.xml")).andExpect(status().isOk())
                .andExpect(content().string(containsString("https://amienigma.com/contact")));
        mvc.perform(get("/")).andExpect(content().string(containsString("\"@type\": \"Organization\"")))
                .andExpect(content().string(containsString("\"sameAs\"")));
        assertThat(ImagoSignupService.validEmail("ok@example.com")).isTrue();
    }
}
