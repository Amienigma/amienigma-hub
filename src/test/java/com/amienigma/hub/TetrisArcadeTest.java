package com.amienigma.hub;

import com.amienigma.hub.work.WorkCatalog;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class TetrisArcadeTest extends TestSupport {
    @Autowired WorkCatalog work;

    @Test
    void tetrisIsListedInArcadeWithBrowserGameAndDownload() throws Exception {
        var arcade = work.groups().stream().filter(g -> g.slug().equals("arcade")).findFirst().orElseThrow();
        assertThat(arcade.items()).extracting(WorkCatalog.Item::name)
                .contains("Aliicide Pink Bunny Arcade", "amienigma Tetris");

        String apk = "/arcade/amienigma-tetris/amienigma-tetris-1.0.0.apk";
        for (String path : new String[]{"/work", "/play/amienigma-tetris"}) {
            mvc.perform(get(path).servletPath(path)).andExpect(status().isOk())
                    .andExpect(content().string(containsString("amienigma Tetris")))
                    .andExpect(content().string(containsString("/icons/amienigma-tetris.png")))
                    .andExpect(content().string(containsString("/arcade/amienigma-tetris")))
                    .andExpect(content().string(containsString(apk)))
                    .andExpect(content().string(containsString("download=\"amienigma-tetris-1.0.0.apk\"")))
                    .andExpect(content().string(containsString("1.0.0")))
                    .andExpect(content().string(containsString("214 KB")))
                    .andExpect(header().doesNotExist("Set-Cookie"));
        }
        mvc.perform(get("/icons/amienigma-tetris.png")).andExpect(status().isOk())
                .andExpect(content().contentType("image/png"));
        mvc.perform(get("/sitemap.xml")).andExpect(status().isOk())
                .andExpect(content().string(containsString("https://amienigma.com/play/amienigma-tetris")));
    }

    @Test
    void tetrisAssetsUseStrictCspAndDownloadOriginalApk() throws Exception {
        var game = mvc.perform(get("/arcade/amienigma-tetris/index.html")).andExpect(status().isOk())
                .andExpect(header().string("Content-Security-Policy", containsString("script-src 'self';")))
                .andExpect(header().string("Content-Security-Policy", not(containsString("unsafe-inline"))))
                .andReturn().getResponse().getContentAsString();
        assertThat(game).doesNotContain("<style", "<script>", "<script type=\"module\">");
        for (String asset : new String[]{"game.js", "offline.js", "game.css"}) {
            mvc.perform(get("/arcade/amienigma-tetris/" + asset)).andExpect(status().isOk());
        }

        var download = mvc.perform(get("/arcade/amienigma-tetris/amienigma-tetris-1.0.0.apk"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/vnd.android.package-archive"))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"amienigma-tetris-1.0.0.apk\""))
                .andReturn().getResponse();
        assertThat(download.getContentAsByteArray()).hasSize(219514);
        String sha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(download.getContentAsByteArray()));
        assertThat(sha).isEqualTo("3f35fad5da3b71f9f76c9466936c5ae1f23bfeefa110660d190dd2403faeb88f");

        var config = new ObjectMapper().readTree(Path.of("vercel.json").toFile());
        String deployedCsp = null;
        for (var rule : config.path("headers")) {
            if (rule.path("source").asText().equals("/arcade/amienigma-tetris/:path*")) {
                for (var h : rule.path("headers")) {
                    if (h.path("key").asText().equals("Content-Security-Policy")) deployedCsp = h.path("value").asText();
                }
            }
        }
        var serverCsp = mvc.perform(get("/arcade/amienigma-tetris/index.html")).andReturn().getResponse()
                .getHeader("Content-Security-Policy");
        assertThat(deployedCsp).isNotNull().isEqualTo(serverCsp);
    }
}
