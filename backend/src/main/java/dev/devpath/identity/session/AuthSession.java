package dev.devpath.identity.session;

import dev.devpath.platform.ids.Uuid7;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

/** One signed-in device. */
@Entity
@Table(name = "auth_sessions")
public class AuthSession {

    @Id
    private UUID id = Uuid7.next();

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "device_label", nullable = false)
    private String deviceLabel;

    @Column(name = "user_agent")
    private String userAgent;

    @Column(name = "last_seen_at", nullable = false)
    private Instant lastSeenAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Version
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AuthSession() {}

    AuthSession(UUID userId, String deviceLabel, String userAgent, Instant now) {
        this.userId = userId;
        this.deviceLabel = deviceLabel;
        this.userAgent = userAgent;
        this.lastSeenAt = now;
    }

    public UUID getId() {
        return id;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
