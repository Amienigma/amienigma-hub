package com.amienigma.hub.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "app_user")
public class User {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(nullable = false, unique = true, length = 32)
    public String username;
    @Column(nullable = false, unique = true, length = 254)
    public String email;
    @Column(name = "password_hash", length = 100)
    public String passwordHash;
    @Column(name = "display_name", nullable = false, length = 48)
    public String displayName;
    @Column(length = 500)
    public String bio;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 16)
    public Role role = Role.USER;
    @Column(nullable = false)
    public boolean enabled = true;
    @Column(name = "github_id", unique = true, length = 64)
    public String githubId;
    @Column(name = "has_avatar", nullable = false)
    public boolean hasAvatar;
    @Column(name = "created_at", nullable = false)
    public Instant createdAt = Instant.now();

    public boolean isMod() { return role.atLeast(Role.MOD); }
    public boolean isAdmin() { return role == Role.ADMIN; }
    public String getInitial() { return displayName == null || displayName.isEmpty() ? "?" : displayName.substring(0, 1).toUpperCase(); }
}
