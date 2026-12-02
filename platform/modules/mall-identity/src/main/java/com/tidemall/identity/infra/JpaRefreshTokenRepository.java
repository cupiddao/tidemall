package com.tidemall.identity.infra;

import com.tidemall.identity.domain.RefreshToken;
import com.tidemall.identity.domain.RefreshTokenRepository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface JpaRefreshTokenRepository extends JpaRepository<RefreshToken, UUID>, RefreshTokenRepository {

    @Override
    Optional<RefreshToken> findByTokenHash(byte[] tokenHash);

    @Override
    default boolean revokeIfActive(UUID id, Instant now) {
        // Spring Data JPA only permits void/Number return types for @Modifying
        // queries, so the row count is bridged to the domain-level boolean here.
        return revokeIfActiveRows(id, now) > 0;
    }

    @Modifying(clearAutomatically = true)
    @Query("update RefreshToken t set t.revokedAt = :now where t.id = :id and t.revokedAt is null")
    int revokeIfActiveRows(@Param("id") UUID id, @Param("now") Instant now);

    @Override
    @Modifying(clearAutomatically = true)
    @Query("update RefreshToken t set t.revokedAt = :now where t.userId = :userId and t.revokedAt is null")
    void revokeAllForUser(@Param("userId") UUID userId, @Param("now") Instant now);
}
