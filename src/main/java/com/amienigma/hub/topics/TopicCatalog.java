package com.amienigma.hub.topics;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.*;

/**
 * The public Topic Archive: topic material only (places, logs, research files), read from
 * {@code classpath:topics/topics.json}. Search is a simple all-words, case-insensitive match over title and text.
 */
@Component
public class TopicCatalog {

    public record Place(String name, String weather, String tempF, String summary, String apis) {}

    public record Doc(String slug, String title, String shelf, String kind, String date, String filename, String text,
                      List<Place> places,
                      @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL) String author,
                      @com.fasterxml.jackson.annotation.JsonProperty("published_at")
                      @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL) String publishedAt,
                      @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL) List<String> headings) {
        public boolean originalArticle() { return "Original article".equals(kind); }
        public List<Place> places() { return places == null ? List.of() : places; }
        public int words() { return text == null ? 0 : text.trim().split("\\s+").length; }
        public boolean externalSource() { return "External article".equals(kind); }
    }

    public record Catalog(String note, List<Doc> docs) {}

    /** One headline in a compiled roundup, with its own publication or coverage date. */
    public record RoundupItem(
        int position, String headline, String description,
        @com.fasterxml.jackson.annotation.JsonProperty("date_label") String dateLabel,
        String date, String outlet,
        @com.fasterxml.jackson.annotation.JsonProperty("published_date") String publishedDate,
        @com.fasterxml.jackson.annotation.JsonProperty("timeframe_mentioned") String timeframeMentioned,
        String section) {}

    /** A group of consecutive headlines under the section heading supplied with the roundup. */
    public record RoundupSection(String id, String title, List<RoundupItem> items) {}

    /** One jump link in the compact table of contents rendered at the top of multi-section entries. */
    public record TocItem(String id, String title, int count) {}

    /** Previous (newer) and Next (older) entries within the same shelf. */
    public record PrevNext(Doc prev, Doc next) {}

    /** Attribution and limited content of an article captured from an external publisher. */
    public record ExternalArticle(
        @com.fasterxml.jackson.annotation.JsonProperty("attribution_banner") String attributionBanner,
        String publisher, String author,
        @com.fasterxml.jackson.annotation.JsonProperty("published_at") String publishedAt,
        @com.fasterxml.jackson.annotation.JsonProperty("source_url") String sourceUrl,
        List<String> tags, String summary, String excerpt,
        List<String> headlines,
        @com.fasterxml.jackson.annotation.JsonProperty("captured_at") String capturedAt,
        @com.fasterxml.jackson.annotation.JsonProperty("captured_day") String capturedDay,
        @com.fasterxml.jackson.annotation.JsonProperty("captured_date") String capturedDate,
        @com.fasterxml.jackson.annotation.JsonProperty("captured_time") String capturedTime,
        @com.fasterxml.jackson.annotation.JsonProperty("captured_stamp") String capturedStamp,
        @com.fasterxml.jackson.annotation.JsonProperty("coverage_label") String coverageLabel,
        @com.fasterxml.jackson.annotation.JsonProperty("coverage_date") String coverageDate,
        String introduction,
        List<RoundupItem> items) {
        public List<String> headlines() { return headlines == null ? List.of() : headlines; }
        public boolean snapshot() { return !headlines().isEmpty(); }
        public List<RoundupItem> items() { return items == null ? List.of() : items; }
        public boolean roundup() { return !items().isEmpty(); }
        public boolean grouped() { return items().stream().anyMatch(i -> i.section() != null); }
        public List<RoundupSection> sections() {
            Map<String, List<RoundupItem>> groups = new LinkedHashMap<>();
            for (var item : items()) {
                groups.computeIfAbsent(item.section() == null ? "" : item.section(), k -> new ArrayList<>()).add(item);
            }
            List<RoundupSection> result = new ArrayList<>();
            int idx = 1;
            for (var entry : groups.entrySet()) {
                String title = entry.getKey();
                String slug = slugify(title);
                String id = "sec-" + idx + (slug.isEmpty() ? "" : "-" + slug);
                result.add(new RoundupSection(id, title, List.copyOf(entry.getValue())));
                idx++;
            }
            return List.copyOf(result);
        }
        public String publishedLabel() {
            if (publishedAt == null) return "Date unverified";
            var t = java.time.OffsetDateTime.parse(publishedAt)
                    .atZoneSameInstant(java.time.ZoneId.of("America/Chicago"));
            return t.format(java.time.format.DateTimeFormatter.ofPattern("MMM d, yyyy, h:mm a z", Locale.US));
        }
    }

    private static final ObjectMapper EXTERNAL_MAPPER = new ObjectMapper()
            .configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    public Optional<ExternalArticle> external(Doc doc) {
        if (!doc.externalSource()) return Optional.empty();
        try {
            return Optional.of(EXTERNAL_MAPPER.readValue(doc.text(), ExternalArticle.class));
        } catch (IOException e) {
            throw new UncheckedIOException("External article record could not be read: " + doc.slug(), e);
        }
    }

    /** A paragraph, list, or section heading in an original article. */
    public record OriginalBlock(String type, String id, String text, List<String> items) {}

    /** Metadata and formatted body of an article written by the site's own author. */
    public record OriginalArticle(String author, String publishedAt, String day, String time, String stamp,
                                  List<OriginalBlock> blocks) {}

    public Optional<OriginalArticle> original(Doc doc) {
        if (!doc.originalArticle()) return Optional.empty();
        var t = java.time.OffsetDateTime.parse(doc.publishedAt())
                .atZoneSameInstant(java.time.ZoneId.of("America/Chicago"));
        java.util.function.Function<String, String> fmt = pattern ->
                t.format(java.time.format.DateTimeFormatter.ofPattern(pattern, Locale.US));
        List<OriginalBlock> blocks = new ArrayList<>();
        List<String> headings = doc.headings() == null ? List.of() : doc.headings();
        int section = 0;
        for (String raw : doc.text().split("\\R")) {
            String line = raw.strip();
            if (line.isEmpty()) continue;
            if (headings.contains(line)) {
                section++;
                String id = "sec-" + section + "-" + slugify(line);
                blocks.add(new OriginalBlock("heading", id, line, List.of()));
            } else if (line.startsWith("* ")) {
                String item = line.substring(2).strip();
                if (!blocks.isEmpty() && blocks.get(blocks.size() - 1).type().equals("list")) {
                    var previous = blocks.remove(blocks.size() - 1);
                    List<String> items = new ArrayList<>(previous.items());
                    items.add(item);
                    blocks.add(new OriginalBlock("list", null, null, List.copyOf(items)));
                } else {
                    blocks.add(new OriginalBlock("list", null, null, List.of(item)));
                }
            } else {
                blocks.add(new OriginalBlock("paragraph", null, line, List.of()));
            }
        }
        return Optional.of(new OriginalArticle(doc.author(), doc.publishedAt(),
                fmt.apply("EEEE, MMMM d, yyyy"), fmt.apply("h:mm a z"),
                fmt.apply("yyyy-MM-dd HH:mm z"), List.copyOf(blocks)));
    }

    /** One search result: the doc and a snippet split around the first hit, so the view can mark it without raw HTML. */
    public record Hit(Doc doc, String before, String match, String after, int count) {}

    private final List<Doc> docs;
    private final Map<String, Doc> bySlug = new LinkedHashMap<>();

    public TopicCatalog() {
        try (InputStream in = new ClassPathResource("topics/topics.json").getInputStream()) {
            Catalog c = new ObjectMapper().readValue(in, Catalog.class);
            List<Doc> sorted = new ArrayList<>(c.docs());
            sorted.sort(Comparator.comparing((Doc d) -> d.date() == null ? "" : d.date()).reversed());
            this.docs = List.copyOf(sorted);
            docs.forEach(d -> bySlug.put(d.slug(), d));
        } catch (IOException e) {
            throw new UncheckedIOException("topics/topics.json could not be read", e);
        }
    }

    public List<Doc> all() { return docs; }

    public List<Doc> latest(int limit) {
        if (limit <= 0) return List.of();
        return docs.subList(0, Math.min(limit, docs.size()));
    }

    public Optional<Doc> find(String slug) { return Optional.ofNullable(bySlug.get(slug)); }

    public List<String> shelves() { return docs.stream().map(Doc::shelf).distinct().sorted().toList(); }

    public Map<String, Long> shelfCounts() {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (String s : shelves()) counts.put(s, 0L);
        for (Doc d : docs) counts.merge(d.shelf(), 1L, Long::sum);
        return Collections.unmodifiableMap(counts);
    }

    public int placeCount() { return docs.stream().mapToInt(d -> d.places().size()).sum(); }

    public List<Hit> search(String query, String shelf) {
        return search(query, shelf, "newest", "all");
    }

    public List<Hit> search(String query, String shelf, String sort, String type) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        String normSort = normalizeSort(sort);
        String normType = normalizeType(type);
        List<String> words = q.isEmpty() ? List.of() : Arrays.stream(q.split("\\s+")).filter(w -> !w.isBlank()).limit(8).toList();
        List<Hit> out = new ArrayList<>();
        for (Doc d : docs) {
            if (shelf != null && !shelf.isBlank() && !shelf.equals(d.shelf())) continue;
            if ("external".equals(normType) && !d.externalSource()) continue;
            if ("original".equals(normType) && d.externalSource()) continue;
            String display = displayText(d);
            String hay = (d.title() + "\n" + d.slug() + "\n" + d.text() + "\n" + display).toLowerCase(Locale.ROOT);
            if (!words.stream().allMatch(hay::contains)) continue;
            if (words.isEmpty()) { out.add(new Hit(d, snippet(display, 0, 220), "", "", 0)); continue; }
            String w = words.get(0);
            int count = 0;
            for (int i = hay.indexOf(w); i >= 0; i = hay.indexOf(w, i + w.length())) count++;
            String text = display;
            int at = text.toLowerCase(Locale.ROOT).indexOf(w);
            if (at < 0) { out.add(new Hit(d, snippet(text, 0, 220), "", "", count)); continue; }
            int from = Math.max(0, at - 110), to = Math.min(text.length(), at + w.length() + 110);
            out.add(new Hit(d, (from > 0 ? "…" : "") + flat(text.substring(from, at)), text.substring(at, at + w.length()),
                    flat(text.substring(at + w.length(), to)) + (to < text.length() ? "…" : ""), count));
        }
        switch (normSort) {
            case "oldest" -> out.sort(Comparator.comparing((Hit h) -> h.doc().date() == null ? "9999-99-99" : h.doc().date())
                    .thenComparing(h -> h.doc().title(), String.CASE_INSENSITIVE_ORDER));
            case "title" -> out.sort(Comparator.comparing((Hit h) -> h.doc().title(), String.CASE_INSENSITIVE_ORDER));
            default -> {
                if (!words.isEmpty()) out.sort(Comparator.comparingInt(Hit::count).reversed());
            }
        }
        return out;
    }

    public static String normalizeSort(String sort) {
        if (sort == null) return "newest";
        return switch (sort.trim().toLowerCase(Locale.ROOT)) {
            case "oldest" -> "oldest";
            case "title", "az" -> "title";
            default -> "newest";
        };
    }

    public static String normalizeType(String type) {
        if (type == null) return "all";
        return switch (type.trim().toLowerCase(Locale.ROOT)) {
            case "external" -> "external";
            case "original" -> "original";
            default -> "all";
        };
    }

    public List<TocItem> toc(Doc doc) {
        var original = original(doc);
        if (original.isPresent()) {
            return original.get().blocks().stream()
                    .filter(b -> b.type().equals("heading"))
                    .map(b -> new TocItem(b.id(), b.text(), 0))
                    .toList();
        }
        var ext = external(doc);
        if (ext.isPresent()) {
            var e = ext.get();
            if (e.grouped()) {
                return e.sections().stream()
                        .map(s -> new TocItem(s.id(), s.title(), s.items().size()))
                        .toList();
            }
            return List.of();
        }
        if (!doc.places().isEmpty()) {
            return List.of(
                    new TocItem("sec-places", "Places", doc.places().size()),
                    new TocItem("sec-full-text", "Full text", 0)
            );
        }
        return List.of();
    }

    public PrevNext neighborsInShelf(Doc doc) {
        List<Doc> inShelf = docs.stream().filter(d -> doc.shelf().equals(d.shelf())).toList();
        int idx = -1;
        for (int i = 0; i < inShelf.size(); i++) {
            if (inShelf.get(i).slug().equals(doc.slug())) { idx = i; break; }
        }
        if (idx < 0) return new PrevNext(null, null);
        Doc prev = idx > 0 ? inShelf.get(idx - 1) : null;
        Doc next = idx + 1 < inShelf.size() ? inShelf.get(idx + 1) : null;
        return new PrevNext(prev, next);
    }

    public String summaryFor(Doc doc) {
        return snippet(displayText(doc), 0, 200);
    }

    public String citationFor(Doc doc) {
        String url = "https://amienigma.com/topics/" + doc.slug();
        var ext = external(doc);
        if (ext.isPresent()) {
            var e = ext.get();
            String by = e.author() != null && !e.author().isBlank() ? " (" + e.author() + ")" : "";
            if (e.roundup() || e.snapshot()) {
                String archived = (e.capturedDate() != null ? e.capturedDate() : doc.date())
                        + (e.capturedTime() != null ? " at " + e.capturedTime() : "");
                return "\"" + doc.title() + ".\" " + e.publisher() + by
                        + ", archived " + archived + ". Amienigma Hub Topic Archive (" + doc.shelf() + "). " + url;
            }
            return "\"" + doc.title() + ".\" " + e.publisher() + by
                    + ", " + e.publishedLabel() + ". Archived on Amienigma Hub Topic Archive (" + doc.shelf() + "). " + url;
        }
        var original = original(doc);
        if (original.isPresent()) {
            var o = original.get();
            return o.author() + ". \"" + doc.title() + ".\" Amienigma Hub Topic Archive (" + doc.shelf() + "), "
                    + o.day() + " at " + o.time() + ". " + url;
        }
        String d = doc.date() != null ? ", " + doc.date() : "";
        return "\"" + doc.title() + ".\" Amienigma Hub Topic Archive (" + doc.shelf() + ")" + d + ". " + url;
    }

    /**
     * Human-readable card text. External-article docs store a JSON record in {@code text};
     * cards must show its summary/introduction/excerpt/headlines, never the raw JSON.
     * The full JSON record stays available on the entry page via {@link #external(Doc)}.
     */
    private String displayText(Doc d) {
        if (!d.externalSource()) return d.text() == null ? "" : d.text();
        try {
            var e = external(d).orElse(null);
            if (e == null) return d.title();
            List<String> parts = new ArrayList<>();
            for (String part : new String[]{e.summary(), e.introduction(), e.excerpt()}) {
                if (part != null && !part.isBlank()) parts.add(part.trim());
            }
            parts.addAll(e.headlines());
            for (var item : e.items()) {
                if (item.headline() != null && !item.headline().isBlank()) parts.add(item.headline().trim());
                if (item.description() != null && !item.description().isBlank()) parts.add(item.description().trim());
            }
            return parts.isEmpty() ? d.title() : String.join("\n", parts);
        } catch (RuntimeException ex) {
            return d.title();
        }
    }

    private static String slugify(String s) {
        if (s == null) return "";
        String clean = s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        return clean.length() > 40 ? clean.substring(0, 40).replaceAll("-$", "") : clean;
    }

    private static String flat(String s) { return s.replaceAll("\\s+", " "); }

    private static String snippet(String text, int from, int len) {
        if (text == null || text.isEmpty()) return "";
        String s = flat(text.substring(from, Math.min(text.length(), from + len)));
        return text.length() > from + len ? s + "…" : s;
    }
}
