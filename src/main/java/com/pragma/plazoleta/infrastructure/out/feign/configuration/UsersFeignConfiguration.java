package com.pragma.plazoleta.infrastructure.out.feign.configuration;

import feign.RequestInterceptor;

import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

public class UsersFeignConfiguration {

    @Bean
    public RequestInterceptor authorizationInterceptor() {

        return requestTemplate -> {

            Authentication authentication =
                    SecurityContextHolder.getContext()
                            .getAuthentication();

            requestTemplate.removeHeader(HttpHeaders.AUTHORIZATION);
            if (authentication instanceof JwtAuthenticationToken jwt
                    && jwt.isAuthenticated()) {

                requestTemplate.header(
                        HttpHeaders.AUTHORIZATION,
                        "Bearer " + jwt.getToken().getTokenValue()
                );
            }
        };
    }
}