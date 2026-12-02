package com.amienigma.hub.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "post_report")
public class PostReport {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @ManyToOne(optional = false) @JoinColumn(name = "post_id") public ForumPost post;
    @ManyToOne(optional = false) @JoinColumn(name = "reporter_id") public User reporter;
    @Column(nullable = false, length = 500) public String reason;
    @Column(nullable = false) public boolean resolved;
    @Column(name = "created_at", nullable = false) public Instant createdAt = Instant.now();
}
