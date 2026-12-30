package com.amienigma.hub.work;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The public portfolio: every public project grouped by studio area, the consolidation lineage,
 * and the featured studio apps that have their own /apps/{slug} portal pages.
 * Read once from {@code classpath:work/work.json}.
 */
@Component
public class WorkCatalog {

    /** Origins the Hub is allowed to embed. Anything else is linked out. */
    public static final Set<String> EMBED_ORIGINS = Set.of(
            "https://amienigma.github.io",
            "https://amienigma-llm.vercel.app",
            "https://108-lock.vercel.app",
            "https://flying-valley-e26lew0.vercel.app");

    public record Link(String label, String url) {}

    public record Download(String url, String filename, String version, String size, String platform) {}

    public record Item(String name, String kind, String status, String description, String site, String siteLabel,
                       String repo, String hubPath, String appPath, boolean internal, List<Link> links,
                       String icon, String detailsPath, Download download) {
        public List<Link> links() { return links == null ? List.of() : links; }
        public String statusLabel() {
            return switch (status == null ? "" : status) {
                case "live" -> "Live";
                case "consolidated" -> "Consolidated";
                case "archived" -> "Archived";
                case "archive" -> "Archive";
                case "lore" -> "Lore seed";
                default -> status;
            };
        }
    }

    public record Group(String slug, String title, String blurb, List<Item> items) {}

    public record Node(String name, String url, String repo) {}

    public record Consolidation(String date, String title, List<Node> from, Node into, String note) {}

    public record App(String slug, String name, String kicker, String tagline, String description,
                      String url, String repo, boolean embed, String accent, String hubPath) {
        public boolean framed() { return embed && canEmbed(url); }

        /** Only the capabilities each cross-origin app needs. No top-level navigation or sandbox escape. */
        public String sandbox() {
            return switch (slug) {
                case "amienigma-ai" -> "allow-scripts allow-same-origin allow-forms allow-popups";
                case "108-lock" -> "allow-scripts allow-same-origin allow-downloads";
                case "html-runtime" -> "allow-scripts allow-same-origin allow-forms allow-popups allow-downloads";
                default -> "allow-scripts";
            };
        }
    }

    public record Catalog(List<Group> groups, List<Consolidation> consolidations, List<App> apps) {}

    private final Catalog catalog;

    public WorkCatalog() {
        var mapper = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, true);
        try (InputStream in = new ClassPathResource("work/work.json").getInputStream()) {
            this.catalog = mapper.readValue(in, Catalog.class);
        } catch (IOException e) {
            throw new UncheckedIOException("work/work.json could not be read", e);
        }
        for (App a : catalog.apps()) {
            if (a.slug() == null || !a.slug().matches("^[a-z0-9-]+$")) {
                throw new IllegalStateException("invalid app slug: " + a.slug());
            }
            if (a.url() == null || !a.url().startsWith("https://")) {
                throw new IllegalStateException("app " + a.slug() + " needs an https URL");
            }
        }
    }

    public List<Group> groups() { return catalog.groups(); }

    public List<Consolidation> consolidations() { return catalog.consolidations(); }

    public List<App> apps() { return catalog.apps(); }

    public Optional<App> findApp(String slug) {
        return catalog.apps().stream().filter(a -> a.slug().equals(slug)).findFirst();
    }

    public int projectCount() { return catalog.groups().stream().mapToInt(g -> g.items().size()).sum(); }

    public long liveCount() {
        return catalog.groups().stream().flatMap(g -> g.items().stream()).filter(i -> "live".equals(i.status())).count();
    }

    public static boolean canEmbed(String url) {
        if (url == null || !url.startsWith("https://")) return false;
        try {
            return EMBED_ORIGINS.contains(URI.create(url).getScheme() + "://" + URI.create(url).getAuthority());
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
    public Item findDetails(String path) {
        return catalog.groups().stream().flatMap(g -> g.items().stream())
                .filter(i -> path.equals(i.detailsPath())).findFirst().orElseThrow();
    }
}
