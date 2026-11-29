package com.pragma.plazoleta.infrastructure.out.feign.configuration;

import feign.RequestInterceptor;
import feign.RequestTemplate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class UsersFeignConfigurationTest {

    private final RequestInterceptor interceptor = new UsersFeignConfiguration().authorizationInterceptor();
    private final Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "RS256").subject("99").build();

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldReplacePreviousAuthorizationInsteadOfAppending() {
        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
        RequestTemplate request = new RequestTemplate().header("authorization", "Bearer another-value");

        interceptor.apply(request);

        assertEquals(List.of("Bearer test-token"), List.copyOf(request.headers().get("Authorization")));
    }

    @Test
    void shouldSkipRelayWithoutAuthentication() {
        RequestTemplate request = new RequestTemplate();
        interceptor.apply(request);

        assertFalse(request.headers().containsKey("Authorization"));
    }

    @Test
    void shouldSkipRelayForUnauthenticatedJwt() {
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
        RequestTemplate request = new RequestTemplate();
        interceptor.apply(request);

        assertFalse(request.headers().containsKey("Authorization"));
    }

    @Test
    void shouldNotRelayOtherAuthenticationCredentials() {
        SecurityContextHolder.getContext().setAuthentication(
                new TestingAuthenticationToken("admin", "test-password", "ROLE_ADMIN"));
        RequestTemplate request = new RequestTemplate().header("Authorization", "Basic previous-value");

        interceptor.apply(request);

        assertFalse(request.headers().containsKey("Authorization"));
    }
}
