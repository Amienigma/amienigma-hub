package com.amienigma.hub.domain;

import jakarta.persistence.*;
import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;

@Entity
@Table(name = "poll_vote")
@IdClass(PollVote.Key.class)
public class PollVote {
    @Id @Column(name = "poll_id") public Long pollId;
    @Id @Column(name = "user_id") public Long userId;
    @Column(name = "option_id", nullable = false) public Long optionId;
    @Column(name = "created_at", nullable = false) public Instant createdAt = Instant.now();

    public static class Key implements Serializable {
        public Long pollId;
        public Long userId;
        public Key() {}
        public Key(Long pollId, Long userId) { this.pollId = pollId; this.userId = userId; }
        @Override public boolean equals(Object o) {
            return o instanceof Key k && Objects.equals(pollId, k.pollId) && Objects.equals(userId, k.userId);
        }
        @Override public int hashCode() { return Objects.hash(pollId, userId); }
    }
}
