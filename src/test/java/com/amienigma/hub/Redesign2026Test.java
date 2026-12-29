package com.amienigma.hub;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class Redesign2026Test extends TestSupport {

    @Test
    void homepageHasGroupedNavMobileBarSignalFeedAndEditorialFooter() throws Exception {
        String html = mvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Security-Policy", containsString("style-src 'self'")))
                .andExpect(header().string("Content-Security-Policy", not(containsString("unsafe-inline"))))
                .andReturn().getResponse().getContentAsString();

        // Grouped desktop primary nav (6 groups) + mobile bottom bar + drawer
        assertThat(html)
                .contains("class=\"nav-primary\"")
                .contains("id=\"nav-dd-explore\"")
                .contains("id=\"nav-dd-projects\"")
                .contains("id=\"nav-dd-apps\"")
                .contains("id=\"nav-dd-archive\"")
                .contains("id=\"nav-dd-community\"")
                .contains("class=\"mobile-bottom-nav\"")
                .contains("id=\"mobile-drawer\"");

        // Display & Accessibility panel with motion & density controls
        assertThat(html)
                .contains("data-rc-size=\"large\"")
                .contains("data-rc-contrast=\"high\"")
                .contains("data-rc-motion=\"reduced\"")
                .contains("data-rc-density=\"compact\"");

        // Redesigned editorial hero + The Signal + 4-column institutional footer
        assertThat(html)
                .contains("home-hero-editorial")
                .contains("signal-feed")
                .contains("site-footer-grid")
                .contains("theoriginalenigmastudios@gmail.com");

        // Standing copy & privacy rules
        String lower = html.toLowerCase();
        assertThat(lower)
                .doesNotContain("mérida")
                .doesNotContain("são paulo")
                .doesNotContain("tampa")
                .doesNotContain("publica")
                .doesNotContain("dixonaaron28@gmail.com");
    }

    @Test
    void deepPagesRenderSemanticBreadcrumbs() throws Exception {
        mvc.perform(get("/apps/amienigma-ai"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("class=\"breadcrumbs\"")))
                .andExpect(content().string(containsString("aria-label=\"Breadcrumb\"")));

        mvc.perform(get("/topics/android-17-vulnerabilities-bugs-privacy"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("class=\"breadcrumbs\"")));
    }
}
