package com.amienigma.hub.security;

import com.amienigma.hub.repo.UserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class HubUserDetailsService implements UserDetailsService {
    private final UserRepository users;

    public HubUserDetailsService(UserRepository users) { this.users = users; }

    @Override
    public UserDetails loadUserByUsername(String login) {
        String key = login == null ? "" : login.trim();
        var user = key.contains("@") ? users.findByEmailIgnoreCase(key) : users.findByUsernameIgnoreCase(key);
        return user.map(u -> new HubPrincipal(u, null))
                .orElseThrow(() -> new UsernameNotFoundException("not found"));
    }
}
