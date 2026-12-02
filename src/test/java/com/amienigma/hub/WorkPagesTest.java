package com.amienigma.hub;

import com.amienigma.hub.work.WorkCatalog;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class WorkPagesTest extends TestSupport {
    @Autowired WorkCatalog work;

    @Test
    void catalogLoadsAndOnlyLinksOutOverHttps() {
        assertThat(work.groups()).extracting(WorkCatalog.Group::slug)
                .contains("music", "arcade", "software", "bots", "archives", "archived");
        assertThat(work.projectCount()).isGreaterThanOrEqualTo(20);
        work.groups().forEach(g -> g.items().forEach(i -> {
            assertThat(i.name()).isNotBlank();
            assertThat(i.description()).isNotBlank();
            if (i.site() != null) assertThat(i.site()).matches(i.internal() ? "^/[a-z0-9/-]+$" : "^https://.+");
            if (i.repo() != null) assertThat(i.repo()).startsWith("https://github.com/Amienigma/");
        }));
        assertThat(work.consolidations()).isNotEmpty();
    }

    @Test
    void workAndConsolidationsArePublic() throws Exception {
        mvc.perform(get("/work")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Software &amp; AI")))
                .andExpect(content().string(containsString("https://github.com/Amienigma/amienigma-llm")))
                .andExpect(content().string(containsString("/arcade/pink-bunny")))
                .andExpect(header().string("Content-Security-Policy", containsString("script-src 'self' 'wasm-unsafe-eval'")));
        mvc.perform(get("/consolidations")).andExpect(status().isOk())
                .andExpect(content().string(containsString("PINKROOT")))
                .andExpect(content().string(containsString("NOCTURNE × 808 PIT")));
        mvc.perform(get("/")).andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/work\"")))
                .andExpect(content().string(containsString("href=\"/consolidations\"")));
    }

    @Test
    void arcadeIsPublicWithItsOwnScopedCsp() throws Exception {
        mvc.perform(get("/arcade/pink-bunny")).andExpect(status().isOk())
                .andExpect(forwardedUrl("/arcade/pink-bunny/index.html"));
        mvc.perform(get("/arcade/pink-bunny/index.html")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Aliicide Pink Bunny Arcade")))
                .andExpect(header().string("Content-Security-Policy", containsString("script-src 'self' 'unsafe-inline'")))
                .andExpect(header().string("Content-Security-Policy", containsString("frame-ancestors 'self'")))
                .andExpect(header().doesNotExist("Set-Cookie"));
        // the relaxation never leaks to the rest of the site
        mvc.perform(get("/studio")).andExpect(status().isOk())
                .andExpect(header().string("Content-Security-Policy", not(containsString("unsafe-inline"))));
    }
}
