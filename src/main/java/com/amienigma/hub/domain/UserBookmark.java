package com.amienigma.hub.domain;

import jakarta.persistence.*;
import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;

@Entity
@Table(name = "user_bookmark")
@IdClass(UserBookmark.Key.class)
public class UserBookmark {
    @Id @Column(name = "user_id") public Long userId;
    @Id @Column(name = "topic_slug", length = 160) public String topicSlug;
    @Column(name = "created_at", nullable = false) public Instant createdAt = Instant.now();

    public UserBookmark() {}

    public UserBookmark(Long userId, String topicSlug) {
        this.userId = userId;
        this.topicSlug = topicSlug;
        this.createdAt = Instant.now();
    }

    public static class Key implements Serializable {
        public Long userId;
        public String topicSlug;
        public Key() {}
        public Key(Long userId, String topicSlug) { this.userId = userId; this.topicSlug = topicSlug; }
        @Override public boolean equals(Object o) {
            return o instanceof Key k && Objects.equals(userId, k.userId) && Objects.equals(topicSlug, k.topicSlug);
        }
        @Override public int hashCode() { return Objects.hash(userId, topicSlug); }
    }
}
