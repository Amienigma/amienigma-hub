package com.amienigma.hub.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "user_avatar")
public class UserAvatar {
    @Id @Column(name = "user_id")
    public Long userId;
    @Column(name = "content_type", nullable = false, length = 32)
    public String contentType;
    @Column(nullable = false)
    public byte[] data;
    @Column(name = "updated_at", nullable = false)
    public Instant updatedAt = Instant.now();
}
