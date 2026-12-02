package com.amienigma.hub.security;

import com.amienigma.hub.repo.UserRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;

/** Only loads when both GitHub env vars are present. */
@Configuration
@ConditionalOnExpression("!'${hub.github.client-id:}'.isBlank() and !'${hub.github.client-secret:}'.isBlank()")
public class GithubOAuthConfig {

    @Bean
    ClientRegistrationRepository githubClientRegistrations(@Value("${hub.github.client-id}") String id,
                                                           @Value("${hub.github.client-secret}") String secret) {
        return new InMemoryClientRegistrationRepository(
                CommonOAuth2Provider.GITHUB.getBuilder("github").clientId(id).clientSecret(secret)
                        .scope("read:user").build());
    }

    @Bean
    HubOAuth2UserService hubOAuth2UserService(UserRepository users) {
        return new HubOAuth2UserService(users);
    }
}
