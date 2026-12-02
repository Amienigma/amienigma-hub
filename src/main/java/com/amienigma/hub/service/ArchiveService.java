package com.amienigma.hub.service;

import com.amienigma.hub.domain.ArchiveEntry;
import com.amienigma.hub.repo.ArchiveRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/** The archive is small (dozens to hundreds of rows), so filtering happens in memory on a sorted list. */
@Service
public class ArchiveService {
    private final ArchiveRepository archive;

    public ArchiveService(ArchiveRepository archive) { this.archive = archive; }

    public record YearGroup(String label, List<ArchiveEntry> entries) {}

    @Transactional(readOnly = true)
    public List<ArchiveEntry> search(String q, String tag, String project, String era) {
        String needle = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        return archive.findAllByOrderBySortDateAscIdAsc().stream()
                .filter(e -> needle.isEmpty() || (e.title + " " + e.summary + " " + e.era + " " + e.dateLabel + " "
                        + String.join(" ", e.tags)).toLowerCase(Locale.ROOT).contains(needle))
                .filter(e -> blank(tag) || e.tags.contains(tag))
                .filter(e -> blank(project) || e.projectSlug.equals(project))
                .filter(e -> blank(era) || e.era.equals(era))
                .toList();
    }

    public List<YearGroup> groupByYear(List<ArchiveEntry> entries) {
        Map<Integer, List<ArchiveEntry>> m = new LinkedHashMap<>();
        for (ArchiveEntry e : entries) m.computeIfAbsent(e.year, k -> new ArrayList<>()).add(e);
        return m.entrySet().stream().map(en -> new YearGroup(String.valueOf(en.getKey()), en.getValue())).toList();
    }

    @Transactional(readOnly = true)
    public ArchiveEntry bySlug(String slug) { return archive.findBySlug(slug).orElseThrow(Errors.NotFound::new); }

    @Transactional(readOnly = true)
    public List<ArchiveEntry> forProject(String slug) { return archive.findByProjectSlugOrderBySortDateAsc(slug); }

    @Transactional(readOnly = true)
    public List<String> tags() { return archive.allTags(); }

    @Transactional(readOnly = true)
    public List<String> eras() { return archive.allEras(); }

    private static boolean blank(String s) { return s == null || s.isBlank(); }
}
