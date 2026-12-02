package com.tidemall.identity.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "app_user", schema = "identity")
public class AppUser {

    @Id
    private UUID id;

    @Column(name = "primary_wallet")
    private String primaryWallet;

    private String nickname;

    @Column(name = "avatar_url")
    private String avatarUrl;

    @Column(nullable = false)
    private String status;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_role", schema = "identity", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "role", nullable = false)
    private Set<String> roles = new HashSet<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AppUser() {
    }

    private AppUser(UUID id, String primaryWallet) {
        this.id = id;
        this.primaryWallet = primaryWallet;
        this.status = "ACTIVE";
        this.roles = new HashSet<>(Set.of("BUYER"));
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public static AppUser create(String wallet) {
        return new AppUser(UUID.randomUUID(), wallet);
    }

    /** 账号密码注册的用户没有钱包，后续可在钱包登录时绑定。 */
    public static AppUser passwordUser(String nickname) {
        AppUser user = new AppUser(UUID.randomUUID(), null);
        user.nickname = nickname;
        return user;
    }

    public boolean hasWallet() {
        return primaryWallet != null;
    }

    public UUID getId() {
        return id;
    }

    public String getPrimaryWallet() {
        return primaryWallet;
    }

    public String getNickname() {
        return nickname;
    }

    public String getAvatarUrl() {
        return avatarUrl;
    }

    public String getStatus() {
        return status;
    }

    public Set<String> getRoles() {
        return Set.copyOf(roles);
    }

    public void rename(String nickname, String avatarUrl) {
        this.nickname = nickname;
        this.avatarUrl = avatarUrl;
        this.updatedAt = Instant.now();
    }

    public boolean hasRole(String role) {
        return roles.contains(role);
    }

    public void grantRole(String role) {
        if (roles.add(role)) {
            this.updatedAt = Instant.now();
        }
    }

    public void revokeRole(String role) {
        if (roles.remove(role)) {
            this.updatedAt = Instant.now();
        }
    }
}
