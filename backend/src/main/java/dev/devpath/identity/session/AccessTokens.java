package dev.devpath.identity.session;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

/** Issues the short-lived access token (ADR-0012). */
@Component
public class AccessTokens {

    public static final Duration LIFETIME = Duration.ofMinutes(10);
    static final String SESSION_CLAIM = "sid";
    static final String MEMBERSHIP_CLAIM = "membership_version";

    private final JwtEncoder encoder;
    private final String keyId;

    AccessTokens(JwtEncoder encoder, @Value("${devpath.tokens.key-id:k1}") String keyId) {
        this.encoder = encoder;
        this.keyId = keyId;
    }

    /** The membership version is 0 until memberships exist (Slice 2, LiveRoles). */
    String issue(UUID userId, UUID sessionId, Instant now) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(TokenSigningConfiguration.ISSUER)
                .subject(userId.toString())
                .issuedAt(now)
                .expiresAt(now.plus(LIFETIME))
                .claim(SESSION_CLAIM, sessionId.toString())
                .claim(MEMBERSHIP_CLAIM, 0L)
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).keyId(keyId).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
