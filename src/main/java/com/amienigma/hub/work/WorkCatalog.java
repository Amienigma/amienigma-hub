package com.amienigma.hub.work;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;

/**
 * The public portfolio: every public project grouped by studio area, plus the consolidation lineage.
 * Read once from {@code classpath:work/work.json}; edit that file to update the Work and Consolidations pages.
 */
@Component
public class WorkCatalog {

    public record Link(String label, String url) {}

    public record Item(String name, String kind, String status, String description, String site, String siteLabel,
                       String repo, String hubPath, boolean internal, List<Link> links) {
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

    public record Catalog(List<Group> groups, List<Consolidation> consolidations) {}

    private final Catalog catalog;

    public WorkCatalog() {
        var mapper = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, true);
        try (InputStream in = new ClassPathResource("work/work.json").getInputStream()) {
            this.catalog = mapper.readValue(in, Catalog.class);
        } catch (IOException e) {
            throw new UncheckedIOException("work/work.json could not be read", e);
        }
    }

    public List<Group> groups() { return catalog.groups(); }

    public List<Consolidation> consolidations() { return catalog.consolidations(); }

    public int projectCount() { return catalog.groups().stream().mapToInt(g -> g.items().size()).sum(); }

    public long liveCount() {
        return catalog.groups().stream().flatMap(g -> g.items().stream()).filter(i -> "live".equals(i.status())).count();
    }
}
