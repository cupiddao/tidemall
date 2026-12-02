package com.tidemall.merchant.domain;

import com.tidemall.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "merchant_staff", schema = "merchant")
public class MerchantStaff extends BaseEntity {

    public static final String ROLE_OWNER = "OWNER";
    public static final String STATUS_ACTIVE = "ACTIVE";

    @Id
    private UUID id;

    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false)
    private String role;

    @Column(nullable = false)
    private String status;

    protected MerchantStaff() {
    }

    private MerchantStaff(UUID merchantId, UUID userId, String role) {
        this.id = UUID.randomUUID();
        this.merchantId = merchantId;
        this.userId = userId;
        this.role = role;
        this.status = STATUS_ACTIVE;
    }

    public static MerchantStaff owner(UUID merchantId, UUID userId) {
        return new MerchantStaff(merchantId, userId, ROLE_OWNER);
    }

    public UUID getId() {
        return id;
    }

    public UUID getMerchantId() {
        return merchantId;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getRole() {
        return role;
    }

    public String getStatus() {
        return status;
    }
}
