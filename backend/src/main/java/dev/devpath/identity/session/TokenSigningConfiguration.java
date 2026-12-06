package dev.devpath.identity.session;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.OctetSequenceKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/**
 * HS256 key for access tokens (ADR-0012). The key comes from the environment. Without one the application refuses to
 * start, unless an ephemeral key is explicitly allowed (local development and tests), in which case a random key is
 * made at startup and tokens stop working when the process restarts.
 */
@Configuration
class TokenSigningConfiguration {

    static final String ISSUER = "devpath";
    private static final int MIN_KEY_BYTES = 32;
    private static final Logger log = LoggerFactory.getLogger(TokenSigningConfiguration.class);

    @Bean
    SecretKey accessTokenKey(
            @Value("${devpath.tokens.signing-key:}") String configured,
            @Value("${devpath.tokens.allow-ephemeral-key:false}") boolean allowEphemeral) {
        if (!configured.isBlank()) {
            byte[] bytes = configured.getBytes(StandardCharsets.UTF_8);
            if (bytes.length < MIN_KEY_BYTES) {
                throw new IllegalStateException(
                        "devpath.tokens.signing-key must be at least " + MIN_KEY_BYTES + " bytes long.");
            }
            return new SecretKeySpec(bytes, "HmacSHA256");
        }
        if (!allowEphemeral) {
            throw new IllegalStateException("Set DEVPATH_TOKENS_SIGNING_KEY (at least " + MIN_KEY_BYTES
                    + " characters) to sign access tokens.");
        }
        log.warn("Using a random access-token key. Tokens stop working when this process restarts.");
        byte[] random = new byte[MIN_KEY_BYTES];
        new SecureRandom().nextBytes(random);
        return new SecretKeySpec(random, "HmacSHA256");
    }

    @Bean
    JwtEncoder accessTokenEncoder(SecretKey accessTokenKey, @Value("${devpath.tokens.key-id:k1}") String keyId) {
        // The key carries its id, so the encoder can match it to the "kid" header (room for rotation later).
        OctetSequenceKey jwk = new OctetSequenceKey.Builder(accessTokenKey)
                .keyID(keyId)
                .algorithm(JWSAlgorithm.HS256)
                .build();
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(jwk)));
    }

    @Bean
    JwtDecoder accessTokenDecoder(SecretKey accessTokenKey) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(accessTokenKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(ISSUER));
        return decoder;
    }
}
