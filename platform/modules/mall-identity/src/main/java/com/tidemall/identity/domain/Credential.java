package com.tidemall.identity.domain;

import com.tidemall.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "credential", schema = "identity")
public class Credential extends BaseEntity {

    public static final int MAX_FAILED_ATTEMPTS = 5;
    public static final Duration LOCK_DURATION = Duration.ofMinutes(15);

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "login_name", nullable = false)
    private String loginName;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(name = "failed_attempts", nullable = false)
    private int failedAttempts;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    protected Credential() {
    }

    private Credential(UUID userId, String loginName, String passwordHash) {
        this.userId = userId;
        this.loginName = loginName;
        this.passwordHash = passwordHash;
        this.failedAttempts = 0;
    }

    public static Credential register(UUID userId, String loginName, String passwordHash) {
        return new Credential(userId, loginName, passwordHash);
    }

    public boolean isLocked(Instant now) {
        return lockedUntil != null && now.isBefore(lockedUntil);
    }

    public void recordFailure(Instant now) {
        this.failedAttempts++;
        if (failedAttempts >= MAX_FAILED_ATTEMPTS) {
            this.lockedUntil = now.plus(LOCK_DURATION);
            this.failedAttempts = 0;
        }
    }

    public void recordSuccess(Instant now) {
        this.failedAttempts = 0;
        this.lockedUntil = null;
        this.lastLoginAt = now;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getLoginName() {
        return loginName;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public int getFailedAttempts() {
        return failedAttempts;
    }

    public Instant getLockedUntil() {
        return lockedUntil;
    }

    public Instant getLastLoginAt() {
        return lastLoginAt;
    }
}
