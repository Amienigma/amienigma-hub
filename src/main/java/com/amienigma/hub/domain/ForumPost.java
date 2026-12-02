package com.amienigma.hub.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "forum_post")
public class ForumPost {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @ManyToOne(optional = false) @JoinColumn(name = "thread_id")
    public ForumThread thread;
    @ManyToOne(optional = false) @JoinColumn(name = "author_id")
    public User author;
    @Column(name = "body_md", nullable = false, length = 10000) public String bodyMd;
    /** Rendered from markdown and passed through the OWASP sanitizer before it is stored. */
    @Column(name = "body_html", nullable = false, length = 40000) public String bodyHtml;
    @Column(nullable = false) public boolean deleted;
    @Column(name = "created_at", nullable = false) public Instant createdAt = Instant.now();
    @Column(name = "edited_at") public Instant editedAt;
}
