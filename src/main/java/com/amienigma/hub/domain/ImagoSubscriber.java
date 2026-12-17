package com.amienigma.hub.domain;

import jakarta.persistence.*;
import java.time.Instant;

/** Someone who asked for IMAGO release alerts. The email is stored normalized (trimmed, lowercase). */
@Entity
@Table(name = "imago_subscriber")
public class ImagoSubscriber {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(nullable = false, unique = true, length = 254)
    public String email;
    @Column(nullable = false, length = 64)
    public String source;
    @Column(name = "created_at", nullable = false)
    public Instant createdAt = Instant.now();

    protected ImagoSubscriber() {}

    public ImagoSubscriber(String email, String source) {
        this.email = email;
        this.source = source;
    }
}
