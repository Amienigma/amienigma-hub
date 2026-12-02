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
            if (i.appPath() != null) assertThat(i.appPath()).matches("^/apps/[a-z0-9-]+$");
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

    @Test
    void featuredAppsHavePublicPortalPagesAndAllowlistedEmbeds() throws Exception {
        assertThat(work.apps()).extracting(WorkCatalog.App::slug)
                .containsExactly("amienigma-ai", "108-lock", "html-runtime");
        work.apps().forEach(a -> assertThat(WorkCatalog.canEmbed(a.url())).isTrue());
        mvc.perform(get("/apps")).andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/apps/amienigma-ai\"")))
                .andExpect(content().string(containsString("href=\"/apps/108-lock\"")))
                .andExpect(content().string(containsString("href=\"/apps/html-runtime\"")));
        mvc.perform(get("/apps/amienigma-ai")).andExpect(status().isOk())
                .andExpect(content().string(containsString("https://amienigma-llm.vercel.app")))
                .andExpect(content().string(containsString("src=\"https://amienigma-llm.vercel.app\"")))
                .andExpect(header().string("Content-Security-Policy", containsString("https://amienigma-llm.vercel.app")));
        mvc.perform(get("/apps/108-lock")).andExpect(status().isOk())
                .andExpect(content().string(containsString("src=\"https://108-lock.vercel.app\"")));
        mvc.perform(get("/apps/html-runtime")).andExpect(status().isOk())
                .andExpect(content().string(containsString("HTML Runtime")))
                .andExpect(content().string(containsString("src=\"https://flying-valley-e26lew0.vercel.app\"")));
        mvc.perform(get("/apps/not-an-app")).andExpect(status().isNotFound());
        mvc.perform(get("/")).andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"featured-apps\"")))
                .andExpect(content().string(containsString("href=\"/apps/amienigma-ai\"")));
        mvc.perform(get("/work")).andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/apps/amienigma-ai\"")))
                .andExpect(content().string(containsString("HTML Runtime")));
        // framing is allowlisted; the Hub itself still refuses to be framed
        mvc.perform(get("/apps/amienigma-ai"))
                .andExpect(header().string("Content-Security-Policy", containsString("frame-ancestors 'none'")))
                .andExpect(header().string("Content-Security-Policy", not(containsString("unsafe-inline"))));
    }
}
