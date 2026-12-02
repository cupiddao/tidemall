package com.tidemall.identity.domain;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenRepository {

    Optional<RefreshToken> findByTokenHash(byte[] tokenHash);

    RefreshToken save(RefreshToken token);

    /**
     * Atomically revokes an active token. Returns {@code true} only if this call
     * performed the {@code revoked_at IS NULL -> :now} transition, so concurrent
     * refreshes of the same token cannot both succeed.
     */
    boolean revokeIfActive(UUID id, Instant now);

    void revokeAllForUser(UUID userId, Instant now);
}
