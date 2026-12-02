package com.amienigma.hub.domain;

import jakarta.persistence.*;
import java.time.Instant;

/** A 1:1 conversation. userA always has the lower id so each pair has exactly one row. */
@Entity
@Table(name = "conversation")
public class Conversation {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @ManyToOne(optional = false) @JoinColumn(name = "user_a_id") public User userA;
    @ManyToOne(optional = false) @JoinColumn(name = "user_b_id") public User userB;
    @Column(name = "last_message_at", nullable = false) public Instant lastMessageAt = Instant.now();

    public boolean hasParticipant(Long userId) {
        return userA.id.equals(userId) || userB.id.equals(userId);
    }

    public User other(Long userId) {
        return userA.id.equals(userId) ? userB : userA;
    }
}
