package com.amienigma.hub.domain;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.Set;

@Entity
@Table(name = "archive_entry")
public class ArchiveEntry {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(nullable = false, unique = true) public String slug;
    @Column(nullable = false) public String title;
    @Column(name = "date_label", nullable = false) public String dateLabel;
    @Column(name = "sort_date", nullable = false) public LocalDate sortDate;
    @Column(name = "entry_year", nullable = false) public int year;
    @Column(nullable = false) public String era;
    @Column(name = "project_slug", nullable = false) public String projectSlug;
    @Column(nullable = false) public String kind;
    @Column(nullable = false, length = 2000) public String summary;
    /** Optional long-form text, shown verbatim (line breaks kept) on the entry page. */
    @Column(columnDefinition = "text") public String body;
    public String url;
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "archive_tag", joinColumns = @JoinColumn(name = "entry_id"))
    @Column(name = "tag")
    @OrderBy
    public Set<String> tags = new LinkedHashSet<>();
}
