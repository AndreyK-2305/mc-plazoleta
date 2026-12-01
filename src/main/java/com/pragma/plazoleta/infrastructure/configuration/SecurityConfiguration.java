package com.pragma.plazoleta.infrastructure.configuration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;

@Configuration
@EnableWebSecurity
@SecurityScheme(
        name = "bearerAuth",
        type = SecuritySchemeType.HTTP,
        scheme = "bearer",
        bearerFormat = "JWT"
)
public class SecurityConfiguration {

    private static final String OWNER_ROLE = "OWNER";
    private static final String CUSTOMER_ROLE = "CUSTOMER";
    private static final String EMPLOYEE_ROLE = "EMPLOYEE";

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtAuthenticationConverter jwtAuthenticationConverter
    ) throws Exception {

        http
                // Protected routes require Authorization: Bearer. Cookies, sessions and HTTP Basic do not authenticate requests.
                .csrf(AbstractHttpConfigurer::disable)

                .sessionManagement(session ->
                        session.sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS
                        )
                )

                .authorizeHttpRequests(auth -> auth

                        .requestMatchers(
                                "/swagger-ui/**",
                                "/swagger-ui.html",
                                "/v3/api-docs/**"
                        ).permitAll()

                        .requestMatchers(
                                HttpMethod.POST, "/restaurants"
                        ).hasRole("ADMIN")

                        .requestMatchers(
                                HttpMethod.GET, "/restaurants"
                        ).hasRole(CUSTOMER_ROLE)

                        .requestMatchers(
                                HttpMethod.POST, "/restaurants/{restaurantId}/employees"
                        ).hasRole(OWNER_ROLE)

                        .requestMatchers(
                                HttpMethod.POST, "/dishes"
                        ).hasRole(OWNER_ROLE)

                        .requestMatchers(
                                HttpMethod.PATCH, "/dishes/*"
                        ).hasRole(OWNER_ROLE)

                        .requestMatchers(
                                HttpMethod.PATCH, "/dishes/*/status"
                        ).hasRole(OWNER_ROLE)
                        .requestMatchers(
                                HttpMethod.GET,
                                "/restaurants/*/dishes"
                        ).hasRole(CUSTOMER_ROLE)
                        .requestMatchers(HttpMethod.POST, "/orders")
                        .hasRole(CUSTOMER_ROLE)

                        .requestMatchers(HttpMethod.GET, "/orders")
                        .hasRole(EMPLOYEE_ROLE)

                        .requestMatchers(
                                HttpMethod.PATCH,
                                "/orders/*/assign",
                                "/orders/*/ready",
                                "/orders/*/deliver"
                        )
                        .hasRole(EMPLOYEE_ROLE)

                        .requestMatchers(
                                HttpMethod.PATCH,
                                "/orders/*/cancel"
                        )
                        .hasRole(CUSTOMER_ROLE)
                        .requestMatchers(HttpMethod.GET, "/restaurants/{restaurantId}/orders/efficiency")
                        .hasRole(OWNER_ROLE)
                        .requestMatchers(HttpMethod.GET, "/orders/{orderId}/traceability")
                        .hasRole(CUSTOMER_ROLE)
                        .anyRequest().denyAll()
                )

                .oauth2ResourceServer(oauth ->
                        oauth.jwt(jwt ->
                                jwt.jwtAuthenticationConverter(
                                        jwtAuthenticationConverter
                                )
                        )
                );

        return http.build();
    }

    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {

        JwtGrantedAuthoritiesConverter authoritiesConverter =
                new JwtGrantedAuthoritiesConverter();

        authoritiesConverter.setAuthoritiesClaimName("role");
        authoritiesConverter.setAuthorityPrefix("ROLE_");

        JwtAuthenticationConverter converter =
                new JwtAuthenticationConverter();

        converter.setJwtGrantedAuthoritiesConverter(
                authoritiesConverter
        );

        return converter;
    }
}
