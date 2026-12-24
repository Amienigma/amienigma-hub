package com.amienigma.hub;

import com.amienigma.hub.service.ArchiveService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ArchiveAndMediaTest extends TestSupport {
    @Autowired ArchiveService archive;

    @Test
    void archiveIsSeededSearchableAndFilterable() throws Exception {
        assertThat(archive.search(null, null, null, null)).hasSizeGreaterThan(30);
        assertThat(archive.search("langostas", null, null, null)).extracting(e -> e.slug).contains("langostas-egestas");
        assertThat(archive.search(null, "black-metal", null, null)).allMatch(e -> e.tags.contains("black-metal"));
        assertThat(archive.search(null, null, "cyroten", null)).allMatch(e -> e.projectSlug.equals("cyroten"));
        var all = archive.search(null, null, null, null);
        for (int i = 1; i < all.size(); i++) assertThat(all.get(i).sortDate).isAfterOrEqualTo(all.get(i - 1).sortDate);
        mvc.perform(get("/archive").param("q", "Rocio")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Cyroten — Rocio (remaster)")));
        mvc.perform(get("/archive/does-not-exist")).andExpect(status().isNotFound());
        mvc.perform(get("/archive/candlelit-boards")).andExpect(status().isOk())
                .andExpect(content().string(containsString("https://aliicide-forum.vercel.app")));
    }

    @Test
    void weatherBreakdownIsFiledUnderItsOwnEraWithBothPartsInOrder() throws Exception {
        var e = archive.bySlug("north-texas-melissa-atmospheric-breakdown-2026");
        assertThat(e.era).isEqualTo("Weather & atmosphere");
        assertThat(e.body).isNotNull();
        assertThat(e.body.indexOf("Part 1: Monday, Dec 21")).isLessThan(e.body.indexOf("Part 2: Friday, Dec 25"));
        for (String s : new String[]{"Tonight (Monday, Dec 21)", "Tuesday (Dec 22)", "Wednesday (Dec 23)", "Thursday (Dec 24)",
                "Friday, Dec 25 (Christmas Day)", "Saturday, Dec 26", "Sunday, Dec 27", "Monday, Dec 28 – Tuesday, Dec 29",
                "Wednesday, Dec 30", "Thursday, Dec 31 (New Year's Eve)", "35% rain chance", "Pacific Decadal Oscillation (PDO)"})
            assertThat(e.body).contains(s);
        assertThat(archive.eras()).contains("Weather & atmosphere");
        assertThat(archive.search(null, null, null, "Weather & atmosphere")).extracting(x -> x.slug)
                .containsExactly("north-texas-melissa-atmospheric-breakdown-2026",
                        "texas-regional-weather-breakdown-2026-12-23");
        mvc.perform(get("/archive")).andExpect(status().isOk())
                .andExpect(content().string(containsString("/archive/north-texas-melissa-atmospheric-breakdown-2026")))
                .andExpect(content().string(containsString("Weather &amp; atmosphere")));
        mvc.perform(get("/archive/north-texas-melissa-atmospheric-breakdown-2026")).andExpect(status().isOk())
                .andExpect(content().string(containsString("class=\"doc-text\"")))
                .andExpect(content().string(containsString("Thursday (Dec 24): Post-Frontal Subsidence &amp; Zonal Flow")))
                .andExpect(content().string(containsString("Thursday, Dec 31 (New Year&#39;s Eve)")));
    }

    @Test
    void texasRegionalWeatherBreakdownIsFiledUnderWeatherEraWithAllSegments() throws Exception {
        var e = archive.bySlug("texas-regional-weather-breakdown-2026-12-23");
        assertThat(e.era).isEqualTo("Weather & atmosphere");
        assertThat(e.kind).isEqualTo("Log");
        assertThat(e.body).isNotNull();
        String[] segments = {"Segment 1: Today’s Statewide Synoptic Story", "Segment 2: Dallas–Fort Worth Metroplex",
                "Segment 3: Greater North Texas & Red River Corridor", "Segment 4: The Texas Panhandle & South Plains",
                "Segment 5: East Texas & The Piney Woods", "Segment 6: Central Texas & The Hill Country",
                "Segment 7: West Texas & The Permian Basin", "Segment 8: The Gulf Coast",
                "Segment 9: South Texas & The Rio Grande Valley", "Broadcast Sign-Off"};
        int prev = -1;
        for (String s : segments) {
            int at = e.body.indexOf(s);
            assertThat(at).as(s).isGreaterThan(prev);
            prev = at;
        }
        assertThat(e.body).contains("| Melissa / McKinney | 44°F | 39°F | 27°F |").doesNotContain("Got it");
        mvc.perform(get("/archive").param("era", "Weather & atmosphere")).andExpect(status().isOk())
                .andExpect(content().string(containsString("/archive/texas-regional-weather-breakdown-2026-12-23")));
        mvc.perform(get("/archive/texas-regional-weather-breakdown-2026-12-23")).andExpect(status().isOk())
                .andExpect(content().string(containsString("class=\"doc-text\"")))
                .andExpect(content().string(containsString("Segment 2: Dallas–Fort Worth Metroplex")))
                .andExpect(content().string(containsString("Broadcast Sign-Off")));
    }

    @Test
    void homeShowsEveryProject() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Aliicide")))
                .andExpect(content().string(containsString("DJ Amienigma")))
                .andExpect(content().string(containsString("Cyroten")))
                .andExpect(content().string(containsString("NOCTURNE × 808 PIT")))
                .andExpect(content().string(containsString("Amienigma AI")))
                .andExpect(content().string(containsString("108 LOCK")));
        mvc.perform(get("/studio")).andExpect(status().isOk()).andExpect(content().string(containsString("/wasm/step808.js")));
    }

    @Test
    void avatarUploadIsValidatedAndReencoded() throws Exception {
        var u = newUser("avatar");
        mvc.perform(multipart("/settings/avatar").file(new MockMultipartFile("avatar", "x.png", "image/png", "not an image at all".getBytes()))
                .with(csrf()).with(as(u))).andExpect(status().isBadRequest());
        byte[] big = new byte[600 * 1024];
        big[0] = (byte) 0x89; big[1] = 'P'; big[2] = 'N'; big[3] = 'G';
        mvc.perform(multipart("/settings/avatar").file(new MockMultipartFile("avatar", "big.png", "image/png", big))
                .with(csrf()).with(as(u))).andExpect(status().isBadRequest());

        BufferedImage img = new BufferedImage(300, 200, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        ImageIO.write(img, "jpg", bos);
        mvc.perform(multipart("/settings/avatar").file(new MockMultipartFile("avatar", "me.jpg", "image/jpeg", bos.toByteArray()))
                .with(csrf()).with(as(u))).andExpect(status().is3xxRedirection());
        byte[] served = mvc.perform(get("/avatar/" + u.username)).andExpect(status().isOk())
                .andExpect(content().contentType("image/png")).andReturn().getResponse().getContentAsByteArray();
        BufferedImage back = ImageIO.read(new java.io.ByteArrayInputStream(served));
        assertThat(back.getWidth()).isEqualTo(256);
        assertThat(back.getHeight()).isEqualTo(256);
    }

    @Test
    void pollsAllowOneVotePerUser() throws Exception {
        var u = newUser("voter");
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/polls/1/vote")
                .with(csrf()).with(as(u)).param("option", "1")).andExpect(status().is3xxRedirection());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/polls/1/vote")
                .with(csrf()).with(as(u)).param("option", "2")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/polls/1").with(as(u))).andExpect(content().string(containsString("1 votes")));
    }
}
