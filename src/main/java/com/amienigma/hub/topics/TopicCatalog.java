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
                      List<Place> places) {
        public List<Place> places() { return places == null ? List.of() : places; }
        public int words() { return text == null ? 0 : text.trim().split("\\s+").length; }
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
    public record RoundupSection(String title, List<RoundupItem> items) {}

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
            groups.forEach((title, grouped) -> result.add(new RoundupSection(title, List.copyOf(grouped))));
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
        if (!"External article".equals(doc.kind())) return Optional.empty();
        try {
            return Optional.of(EXTERNAL_MAPPER.readValue(doc.text(), ExternalArticle.class));
        } catch (IOException e) {
            throw new UncheckedIOException("External article record could not be read: " + doc.slug(), e);
        }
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

    public Optional<Doc> find(String slug) { return Optional.ofNullable(bySlug.get(slug)); }

    public List<String> shelves() { return docs.stream().map(Doc::shelf).distinct().sorted().toList(); }

    public int placeCount() { return docs.stream().mapToInt(d -> d.places().size()).sum(); }

    public List<Hit> search(String query, String shelf) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<String> words = q.isEmpty() ? List.of() : Arrays.stream(q.split("\\s+")).filter(w -> !w.isBlank()).limit(8).toList();
        List<Hit> out = new ArrayList<>();
        for (Doc d : docs) {
            if (shelf != null && !shelf.isBlank() && !shelf.equals(d.shelf())) continue;
            String display = displayText(d);
            String hay = (d.title() + "\n" + d.text() + "\n" + display).toLowerCase(Locale.ROOT);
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
        if (!words.isEmpty()) out.sort(Comparator.comparingInt(Hit::count).reversed());
        return out;
    }

    /**
     * Human-readable card text. External-article docs store a JSON record in {@code text};
     * cards must show its summary/introduction/excerpt/headlines, never the raw JSON.
     * The full JSON record stays available on the entry page via {@link #external(Doc)}.
     */
    private String displayText(Doc d) {
        if (!"External article".equals(d.kind())) return d.text() == null ? "" : d.text();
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

    private static String flat(String s) { return s.replaceAll("\\s+", " "); }

    private static String snippet(String text, int from, int len) {
        String s = flat(text.substring(from, Math.min(text.length(), from + len)));
        return text.length() > from + len ? s + "…" : s;
    }
}
