package com.amienigma.hub.security;

import com.amienigma.hub.domain.Role;
import com.amienigma.hub.domain.User;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.oauth2.core.user.OAuth2User;

import java.io.Serial;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** One principal type for both password and GitHub sign-in, so controllers only ever see this. */
public class HubPrincipal implements UserDetails, OAuth2User {
    @Serial private static final long serialVersionUID = 1L;

    private final Long id;
    private final String username;
    private final String passwordHash;
    private final Role role;
    private final boolean enabled;
    private final Map<String, Object> attributes;

    public HubPrincipal(User u, Map<String, Object> attributes) {
        this.id = u.id;
        this.username = u.username;
        this.passwordHash = u.passwordHash;
        this.role = u.role;
        this.enabled = u.enabled;
        this.attributes = attributes == null ? Map.of() : Map.copyOf(attributes);
    }

    public Long getId() { return id; }
    public Role getRole() { return role; }
    public boolean isMod() { return role.atLeast(Role.MOD); }
    public boolean isAdmin() { return role == Role.ADMIN; }

    @Override public Collection<? extends GrantedAuthority> getAuthorities() {
        List<GrantedAuthority> list = new ArrayList<>();
        for (Role r : Role.values()) {
            if (role.atLeast(r)) list.add(new SimpleGrantedAuthority("ROLE_" + r.name()));
        }
        return list;
    }
    @Override public String getPassword() { return passwordHash; }
    @Override public String getUsername() { return username; }
    @Override public boolean isEnabled() { return enabled; }
    @Override public boolean isAccountNonLocked() { return enabled; }
    @Override public Map<String, Object> getAttributes() { return attributes; }
    @Override public String getName() { return username; }
}
