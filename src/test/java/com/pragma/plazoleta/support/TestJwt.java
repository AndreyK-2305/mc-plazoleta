package com.pragma.plazoleta.support;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.io.ByteArrayResource;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.function.Consumer;

public final class TestJwt {

    private static final KeyPair TRUSTED = newKeyPair();
    private static final KeyPair UNTRUSTED = newKeyPair();

    private TestJwt() {
    }

    public static String token(String role, long subject) {
        return signed(claims(role, Long.toString(subject)), TRUSTED, JWSAlgorithm.RS256);
    }

    public static String token(Consumer<JWTClaimsSet.Builder> change) {
        var claims = claims("OWNER", "1");
        change.accept(claims);
        return signed(claims, TRUSTED, JWSAlgorithm.RS256);
    }

    public static String wrongKey() {
        return signed(claims("OWNER", "1"), UNTRUSTED, JWSAlgorithm.RS256);
    }

    public static String rs512() {
        return signed(claims("OWNER", "1"), TRUSTED, JWSAlgorithm.RS512);
    }

    public static String hs256() {
        var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims("OWNER", "1").build());
        try {
            jwt.sign(new MACSigner(new byte[32]));
            return jwt.serialize();
        } catch (JOSEException exception) {
            throw new IllegalStateException(exception);
        }
    }

    public static String tampered() {
        String[] parts = token("OWNER", 1L).split("\\.");
        byte[] signature = Base64.getUrlDecoder().decode(parts[2]);
        signature[0] ^= 1;
        return parts[0] + "." + parts[1] + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(signature);
    }

    private static JWTClaimsSet.Builder claims(String role, String subject) {
        Instant now = Instant.now();
        return new JWTClaimsSet.Builder()
                .issuer("mc-users")
                .audience("food-court")
                .subject(subject)
                .claim("role", role)
                .issueTime(Date.from(now.minusSeconds(180)))
                .expirationTime(Date.from(now.plusSeconds(300)));
    }

    private static String signed(JWTClaimsSet.Builder claims, KeyPair key, JWSAlgorithm algorithm) {
        var jwt = new SignedJWT(new JWSHeader(algorithm), claims.build());
        try {
            jwt.sign(new RSASSASigner(key.getPrivate()));
            return jwt.serialize();
        } catch (JOSEException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static KeyPair newKeyPair() {
        try {
            var generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException(exception);
        }
    }

    public static class Initializer implements ApplicationContextInitializer<ConfigurableApplicationContext> {

        @Override
        public void initialize(ConfigurableApplicationContext context) {
            String pem = "-----BEGIN PUBLIC KEY-----\n"
                    + Base64.getMimeEncoder(64, new byte[]{'\n'}).encodeToString(TRUSTED.getPublic().getEncoded())
                    + "\n-----END PUBLIC KEY-----\n";
            context.addProtocolResolver((location, loader) -> "test-rsa:public".equals(location)
                    ? new ByteArrayResource(pem.getBytes(StandardCharsets.US_ASCII))
                    : null);
            TestPropertyValues.of("security.jwt.public-key=test-rsa:public").applyTo(context);
        }
    }
}
