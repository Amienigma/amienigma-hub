package com.amienigma.hub.service;

import com.amienigma.hub.domain.*;
import com.amienigma.hub.repo.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Upserts projects and archive entries from seed/*.json (built from docs/content-map.md) on every start,
 * keyed by slug. Optionally adds a few starter threads, a poll and a wall note from the studio account.
 * Runs before the web server opens its port (see {@link Startup}), so a scale-from-zero instance never serves
 * a request against a half-seeded database.
 */
@Component
public class ContentSeeder {
    @Component
    static class Startup implements SmartInitializingSingleton {
        private final ContentSeeder seeder;
        Startup(ContentSeeder seeder) { this.seeder = seeder; }   // the transactional proxy
        @Override public void afterSingletonsInstantiated() {
            try { seeder.run(); } catch (IOException e) { throw new java.io.UncheckedIOException(e); }
        }
    }

    private static final Logger log = LoggerFactory.getLogger(ContentSeeder.class);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US);
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMM yyyy", Locale.US);
    public static final String STUDIO_USERNAME = "oes-studio";

    private final ObjectMapper json = new ObjectMapper();
    private final ProjectRepository projects;
    private final ArchiveRepository archive;
    private final UserRepository users;
    private final ForumCategoryRepository categories;
    private final ForumThreadRepository threads;
    private final ForumPostRepository posts;
    private final PollRepository polls;
    private final PollOptionRepository pollOptions;
    private final WallPostRepository wall;
    private final MarkdownService markdown;
    private final boolean demoSeed;

    public ContentSeeder(ProjectRepository projects, ArchiveRepository archive, UserRepository users,
                         ForumCategoryRepository categories, ForumThreadRepository threads, ForumPostRepository posts,
                         PollRepository polls, PollOptionRepository pollOptions, WallPostRepository wall,
                         MarkdownService markdown, @Value("${hub.demo-seed:true}") boolean demoSeed) {
        this.projects = projects; this.archive = archive; this.users = users; this.categories = categories;
        this.threads = threads; this.posts = posts; this.polls = polls; this.pollOptions = pollOptions;
        this.wall = wall; this.markdown = markdown; this.demoSeed = demoSeed;
    }

    @Transactional
    public void run() throws IOException {
        int p = seedProjects(), a = seedArchive();
        log.info("Content seed: {} projects, {} archive entries", p, a);
        if (demoSeed && threads.count() == 0) seedCommunity();
    }

    private JsonNode read(String path) throws IOException {
        try (InputStream in = new ClassPathResource(path).getInputStream()) { return json.readTree(in); }
    }

    int seedProjects() throws IOException {
        int pos = 0;
        for (JsonNode n : read("seed/projects.json")) {
            Project pr = projects.findBySlug(n.get("slug").asText()).orElseGet(Project::new);
            pr.slug = n.get("slug").asText();
            pr.name = n.get("name").asText();
            pr.kind = n.get("kind").asText();
            pr.status = n.get("status").asText();
            pr.accent = n.path("accent").asText("pink");
            pr.url = n.path("url").asText(null);
            pr.embed = n.path("embed").asBoolean(false);
            pr.tagline = n.get("tagline").asText();
            pr.description = n.get("description").asText();
            pr.position = pos++;
            projects.save(pr);
        }
        return pos;
    }

    int seedArchive() throws IOException {
        int count = 0;
        for (JsonNode n : read("seed/archive.json")) {
            ArchiveEntry e = archive.findBySlug(n.get("slug").asText()).orElseGet(ArchiveEntry::new);
            e.slug = n.get("slug").asText();
            e.title = n.get("title").asText();
            String date = n.get("date").asText();
            e.sortDate = n.has("sort") ? LocalDate.parse(n.get("sort").asText()) : parseDate(date);
            e.year = e.sortDate.getYear();
            e.dateLabel = n.has("dateLabel") ? n.get("dateLabel").asText() : label(date);
            e.era = n.get("era").asText();
            e.projectSlug = n.get("project").asText();
            e.kind = n.get("kind").asText();
            e.summary = n.get("summary").asText();
            String body = n.path("body").asText("");
            e.body = body.isBlank() ? null : body;
            String url = n.path("url").asText("");
            e.url = url.isBlank() ? null : url;
            java.util.List<String> nextTags = new java.util.ArrayList<>();
            n.path("tags").forEach(t -> nextTags.add(t.asText()));
            if (!e.tags.equals(nextTags)) { e.tags.clear(); e.tags.addAll(nextTags); }
            archive.save(e);
            count++;
        }
        return count;
    }

    static LocalDate parseDate(String d) {
        if (d.matches("\\d{4}-\\d{2}-\\d{2}")) return LocalDate.parse(d);
        if (d.matches("\\d{4}-\\d{2}")) return LocalDate.parse(d + "-01");
        return LocalDate.of(Integer.parseInt(d.substring(0, 4)), 1, 1);
    }

    static String label(String d) {
        if (d.matches("\\d{4}-\\d{2}-\\d{2}")) return LocalDate.parse(d).format(DAY);
        if (d.matches("\\d{4}-\\d{2}")) return LocalDate.parse(d + "-01").format(MONTH);
        return d;
    }

    private void seedCommunity() {
        User studio = users.findByUsernameIgnoreCase(STUDIO_USERNAME).orElseGet(() -> {
            User u = new User();
            u.username = STUDIO_USERNAME;
            u.email = "studio@hub.invalid";
            u.displayName = "The Original Enigma Studios";
            u.bio = "Official studio account. Art survives where systems decay.";
            u.role = Role.MOD;
            u.passwordHash = null; // cannot sign in with a password
            return users.save(u);
        });
        thread(studio, "announcements", "Welcome to the corridor",
                """
                This is the community hub for **The Original Enigma Studios**: Aliicide, DJ Amienigma, Cyroten,
                NOCTURNE × 808 PIT, Amienigma AI and 108 LOCK under one roof.

                - Browse the **Archive** for the timeline from the 2015 Florida years to now.
                - Make a beat in the **Studio** (the toy is C++ compiled to WebAssembly).
                - Sign the **Wall**, vote in the **Poll**, and DM each other.

                Be kind. Report anything that crosses a line and a moderator will look.
                """, true);
        thread(studio, "nocturne", "Share your NOCTURNE patterns",
                "Post a share link or describe the groove: city, BPM, hat rolls, chord mode. Bug reports welcome too.", false);
        thread(studio, "aliicide", "IMAGO watch",
                "The teaser is out; the album isn't yet. Theories, favourite Pink Bunny moments and Langostas lore go here.", false);

        Poll poll = new Poll();
        poll.question = "Which corridor should get the next big update?";
        poll.createdBy = studio;
        poll = polls.save(poll);
        String[] opts = {"NOCTURNE × 808 PIT", "Amienigma AI", "Aliicide / IMAGO visuals", "The Archive"};
        for (int i = 0; i < opts.length; i++) {
            PollOption o = new PollOption();
            o.pollId = poll.id; o.label = opts[i]; o.position = i;
            pollOptions.save(o);
        }
        WallPost w = new WallPost();
        w.author = studio;
        w.body = "First mark on the wall. Leave yours.";
        wall.save(w);
        log.info("Demo community content seeded");
    }

    private void thread(User author, String cat, String title, String body, boolean pinned) {
        ForumCategory c = categories.findBySlug(cat).orElseThrow();
        ForumThread t = new ForumThread();
        t.category = c; t.author = author; t.title = title; t.pinned = pinned;
        t = threads.save(t);
        ForumPost p = new ForumPost();
        p.thread = t; p.author = author; p.bodyMd = body.strip(); p.bodyHtml = markdown.render(p.bodyMd);
        posts.save(p);
    }
}
