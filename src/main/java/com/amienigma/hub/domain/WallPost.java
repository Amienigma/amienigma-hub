package com.amienigma.hub.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "wall_post")
public class WallPost {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @ManyToOne(optional = false) @JoinColumn(name = "author_id") public User author;
    @Column(nullable = false, length = 280) public String body;
    @Column(nullable = false) public boolean hidden;
    @Column(name = "created_at", nullable = false) public Instant createdAt = Instant.now();
}
