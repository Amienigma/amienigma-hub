package com.amienigma.hub.security;

import com.amienigma.hub.domain.User;
import com.amienigma.hub.repo.UserRepository;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/**
 * Maps a GitHub login to a local account. GitHub accounts are never auto-linked to an existing
 * email/password account (that would let anyone with a matching GitHub email take it over).
 */
public class HubOAuth2UserService extends DefaultOAuth2UserService {
    private final UserRepository users;

    public HubOAuth2UserService(UserRepository users) { this.users = users; }

    @Override
    @Transactional
    public OAuth2User loadUser(OAuth2UserRequest request) throws OAuth2AuthenticationException {
        OAuth2User gh = super.loadUser(request);
        String ghId = String.valueOf(gh.getAttributes().get("id"));
        String login = String.valueOf(gh.getAttributes().getOrDefault("login", "github"));
        User user = users.findByGithubId(ghId).orElseGet(() -> {
            User u = new User();
            u.githubId = ghId;
            String base = ("gh-" + login).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "");
            if (base.length() > 24) base = base.substring(0, 24);
            String name = base;
            for (int i = 2; users.existsByUsernameIgnoreCase(name); i++) name = base + i;
            u.username = name;
            u.displayName = login.length() > 48 ? login.substring(0, 48) : login;
            u.email = ghId + "+" + name + "@users.noreply.github.com";
            return users.save(u);
        });
        if (!user.enabled) throw new OAuth2AuthenticationException(new OAuth2Error("account_disabled"));
        return new HubPrincipal(user, gh.getAttributes());
    }
}
