package com.amienigma.hub.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "poll")
public class Poll {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(nullable = false, length = 200) public String question;
    @ManyToOne(optional = false) @JoinColumn(name = "created_by") public User createdBy;
    @Column(nullable = false) public boolean closed;
    @Column(name = "created_at", nullable = false) public Instant createdAt = Instant.now();
}
