package com.amienigma.hub.domain;

import jakarta.persistence.*;
import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;

@Entity
@Table(name = "user_block")
@IdClass(UserBlock.Key.class)
public class UserBlock {
    @Id @Column(name = "blocker_id") public Long blockerId;
    @Id @Column(name = "blocked_id") public Long blockedId;
    @Column(name = "created_at", nullable = false) public Instant createdAt = Instant.now();

    public static class Key implements Serializable {
        public Long blockerId;
        public Long blockedId;
        public Key() {}
        public Key(Long blockerId, Long blockedId) { this.blockerId = blockerId; this.blockedId = blockedId; }
        @Override public boolean equals(Object o) {
            return o instanceof Key k && Objects.equals(blockerId, k.blockerId) && Objects.equals(blockedId, k.blockedId);
        }
        @Override public int hashCode() { return Objects.hash(blockerId, blockedId); }
    }
}
