package dev.devpath.identity.token;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuthTokenRepository extends JpaRepository<AuthToken, UUID> {

    Optional<AuthToken> findByTokenHash(String tokenHash);

    /** Single use, enforced by the database: of two simultaneous requests exactly one gets 1 back. */
    @Modifying
    @Query("update AuthToken t set t.usedAt = :now, t.updatedAt = :now, t.version = t.version + 1"
            + " where t.tokenHash = :hash and t.purpose = :purpose and t.usedAt is null and t.expiresAt > :now")
    int consume(@Param("hash") String hash, @Param("purpose") AuthTokenPurpose purpose, @Param("now") Instant now);

    @Modifying
    @Query("update AuthToken t set t.usedAt = :now, t.updatedAt = :now, t.version = t.version + 1"
            + " where t.userId = :userId and t.purpose = :purpose and t.usedAt is null")
    int invalidateOpen(
            @Param("userId") UUID userId, @Param("purpose") AuthTokenPurpose purpose, @Param("now") Instant now);
}
