package com.pragma.plazoleta.infrastructure.configuration;

import com.pragma.plazoleta.infrastructure.constants.InfrastructureProperties;
import com.pragma.plazoleta.infrastructure.constants.JwtConstants;
import com.pragma.plazoleta.domain.constants.RoleConstants;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;

import java.io.IOException;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

@Configuration
public class JwtConfiguration {

    @Bean
    public JwtDecoder jwtDecoder(
            @Value(InfrastructureProperties.SECURITY_JWT_PUBLIC_KEY) Resource publicKey
    ) throws IOException {

        try (var publicStream = publicKey.getInputStream()) {

            RSAPublicKey rsaPublicKey =
                    RsaKeyConverters.x509().convert(publicStream);

            NimbusJwtDecoder decoder = NimbusJwtDecoder
                    .withPublicKey(rsaPublicKey)
                    .signatureAlgorithm(SignatureAlgorithm.RS256)
                    .build();

            OAuth2TokenValidator<Jwt> issuerValidator =
                    JwtValidators.createDefaultWithIssuer(JwtConstants.ISSUER);

            OAuth2TokenValidator<Jwt> audienceValidator =
                    new JwtClaimValidator<List<String>>(
                            "aud",
                            audience -> audience != null
                                    && audience.contains(JwtConstants.AUDIENCE)
                    );

            OAuth2TokenValidator<Jwt> expirationValidator =
                    new JwtClaimValidator<Instant>(
                            "exp", Objects::nonNull
                    );

            OAuth2TokenValidator<Jwt> roleValidator =
                    new JwtClaimValidator<Object>(
                            JwtConstants.ROLE_CLAIM,
                            role -> role instanceof String && List.of(
                                    "ADMIN",
                                    RoleConstants.OWNER_ROLE,
                                    RoleConstants.EMPLOYEE_ROLE,
                                    RoleConstants.CUSTOMER_ROLE
                            ).contains(role)
                    );

            OAuth2TokenValidator<Jwt> subjectValidator =
                    new JwtClaimValidator<String>(
                            "sub",
                            JwtConfiguration::isValidSubject
                    );

            decoder.setJwtValidator(
                    new DelegatingOAuth2TokenValidator<>(
                            issuerValidator,
                            audienceValidator,
                            expirationValidator,
                            roleValidator,
                            subjectValidator
                    )
            );

            return decoder;
        }
    }

    private static boolean isValidSubject(String subject) {

        if (subject == null) {
            return false;
        }

        try {
            return Long.parseLong(subject) > 0;
        } catch (NumberFormatException exception) {
            return false;
        }
    }
}