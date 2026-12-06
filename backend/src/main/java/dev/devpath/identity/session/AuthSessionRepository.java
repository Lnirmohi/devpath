package dev.devpath.identity.session;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface AuthSessionRepository extends JpaRepository<AuthSession, UUID> {}
