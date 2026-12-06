package com.tidemall.identity.domain;

import com.tidemall.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "admin_mfa", schema = "identity")
public class AdminMfa extends BaseEntity {

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Column(nullable = false)
    private String secret;

    @Column(name = "recovery_codes", nullable = false)
    private String recoveryCodes = "";

    @Column(nullable = false)
    private boolean enabled;

    @Column(name = "last_used_step")
    private Long lastUsedStep;

    protected AdminMfa() {
    }

    public static AdminMfa pending(UUID userId, String secret, String recoveryCodes) {
        AdminMfa mfa = new AdminMfa();
        mfa.userId = userId;
        mfa.secret = secret;
        mfa.recoveryCodes = recoveryCodes;
        mfa.enabled = false;
        return mfa;
    }

    public void enable(String secret, String recoveryCodes, long step) {
        this.secret = secret;
        this.recoveryCodes = recoveryCodes;
        this.enabled = true;
        this.lastUsedStep = step;
    }

    public void markUsed(long step) {
        this.lastUsedStep = step;
    }

    public void consumeRecoveryCode(String remaining) {
        this.recoveryCodes = remaining;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getSecret() {
        return secret;
    }

    public String getRecoveryCodes() {
        return recoveryCodes;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public Long getLastUsedStep() {
        return lastUsedStep;
    }
}
