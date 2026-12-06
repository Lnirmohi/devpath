package dev.devpath.identity.account;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmail(String email);

    /** Atomic against concurrent sign-ups for the same address: exactly one caller gets 1 back. */
    @Modifying
    @Query(
            value = "insert into users (id, email, password_hash) values (:id, :email, :hash)"
                    + " on conflict (email) do nothing",
            nativeQuery = true)
    int insertIfAbsent(@Param("id") UUID id, @Param("email") String email, @Param("hash") String hash);

    @Modifying
    @Query("update User u set u.emailVerifiedAt = coalesce(u.emailVerifiedAt, :now), u.updatedAt = :now,"
            + " u.version = u.version + 1 where u.id = :id")
    int markEmailVerified(@Param("id") UUID id, @Param("now") Instant now);
}
