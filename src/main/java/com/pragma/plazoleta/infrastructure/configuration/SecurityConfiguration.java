package com.pragma.plazoleta.infrastructure.configuration;

import com.pragma.plazoleta.infrastructure.constants.JwtConstants;
import com.pragma.plazoleta.domain.constants.RoleConstants;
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
                        ).hasRole(RoleConstants.CUSTOMER_ROLE)

                        .requestMatchers(
                                HttpMethod.POST, "/restaurants/{restaurantId}/employees"
                        ).hasRole(RoleConstants.OWNER_ROLE)

                        .requestMatchers(
                                HttpMethod.POST, "/dishes"
                        ).hasRole(RoleConstants.OWNER_ROLE)

                        .requestMatchers(
                                HttpMethod.PATCH, "/dishes/*"
                        ).hasRole(RoleConstants.OWNER_ROLE)

                        .requestMatchers(
                                HttpMethod.PATCH, "/dishes/*/status"
                        ).hasRole(RoleConstants.OWNER_ROLE)
                        .requestMatchers(
                                HttpMethod.GET,
                                "/restaurants/*/dishes"
                        ).hasRole(RoleConstants.CUSTOMER_ROLE)
                        .requestMatchers(HttpMethod.POST, "/orders")
                        .hasRole(RoleConstants.CUSTOMER_ROLE)

                        .requestMatchers(HttpMethod.GET, "/orders")
                        .hasRole(RoleConstants.EMPLOYEE_ROLE)

                        .requestMatchers(
                                HttpMethod.PATCH,
                                "/orders/*/assign",
                                "/orders/*/ready",
                                "/orders/*/deliver"
                        )
                        .hasRole(RoleConstants.EMPLOYEE_ROLE)

                        .requestMatchers(
                                HttpMethod.PATCH,
                                "/orders/*/cancel"
                        )
                        .hasRole(RoleConstants.CUSTOMER_ROLE)
                        .requestMatchers(HttpMethod.GET, "/restaurants/{restaurantId}/orders/efficiency")
                        .hasRole(RoleConstants.OWNER_ROLE)
                        .requestMatchers(HttpMethod.GET, "/orders/{orderId}/traceability")
                        .hasRole(RoleConstants.CUSTOMER_ROLE)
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

        authoritiesConverter.setAuthoritiesClaimName(JwtConstants.ROLE_CLAIM);
        authoritiesConverter.setAuthorityPrefix("ROLE_");

        JwtAuthenticationConverter converter =
                new JwtAuthenticationConverter();

        converter.setJwtGrantedAuthoritiesConverter(
                authoritiesConverter
        );

        return converter;
    }
}
