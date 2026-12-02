package com.amienigma.hub.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "forum_thread")
public class ForumThread {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @ManyToOne(optional = false) @JoinColumn(name = "category_id")
    public ForumCategory category;
    @ManyToOne(optional = false) @JoinColumn(name = "author_id")
    public User author;
    @Column(nullable = false, length = 140) public String title;
    @Column(nullable = false) public boolean pinned;
    @Column(nullable = false) public boolean locked;
    @Column(nullable = false) public boolean deleted;
    @Column(name = "reply_count", nullable = false) public int replyCount;
    @Column(name = "created_at", nullable = false) public Instant createdAt = Instant.now();
    @Column(name = "last_post_at", nullable = false) public Instant lastPostAt = Instant.now();
}
