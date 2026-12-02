package com.amienigma.hub.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "direct_message")
public class DirectMessage {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @ManyToOne(optional = false) @JoinColumn(name = "conversation_id") public Conversation conversation;
    @ManyToOne(optional = false) @JoinColumn(name = "sender_id") public User sender;
    @Column(nullable = false, length = 4000) public String body;
    @Column(name = "created_at", nullable = false) public Instant createdAt = Instant.now();
    @Column(name = "read_at") public Instant readAt;
}
