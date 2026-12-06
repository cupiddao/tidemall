package com.tidemall.points.domain;

import com.tidemall.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "ledger", schema = "points")
public class PointsLedger extends BaseEntity {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PointsLedgerType type;

    @Column(nullable = false)
    private long delta;

    @Column(name = "balance_after", nullable = false)
    private long balanceAfter;

    @Column(name = "ref_type")
    private String refType;

    @Column(name = "ref_id")
    private UUID refId;

    private String remark;

    protected PointsLedger() {
    }

    public static PointsLedger grant(UUID userId, long points, long balanceAfter, String remark) {
        return entry(userId, PointsLedgerType.GRANT, points, balanceAfter, null, null, remark);
    }

    public static PointsLedger redeem(UUID userId, long points, long balanceAfter, UUID redemptionId,
                                      String remark) {
        return entry(userId, PointsLedgerType.REDEEM, -points, balanceAfter,
                "REDEMPTION", redemptionId, remark);
    }

    public static PointsLedger refund(UUID userId, long points, long balanceAfter, UUID orderId,
                                      String remark) {
        return entry(userId, PointsLedgerType.REFUND, points, balanceAfter, "ORDER_REFUND",
                orderId, remark);
    }

    public static PointsLedger catalogRedeem(UUID userId, long points, long balanceAfter,
                                             UUID redemptionId, String remark) {
        return entry(userId, PointsLedgerType.REDEEM, -points, balanceAfter, "CATALOG_REDEMPTION",
                redemptionId, remark);
    }

    public static PointsLedger yield(UUID userId, long points, long balanceAfter, UUID positionId,
                                     String remark) {
        return entry(userId, PointsLedgerType.YIELD, points, balanceAfter, "YIELD_POSITION",
                positionId, remark);
    }

    private static PointsLedger entry(UUID userId, PointsLedgerType type, long delta, long balanceAfter,
                                      String refType, UUID refId, String remark) {
        if (delta == 0) {
            throw new IllegalArgumentException("ledger delta must not be zero");
        }
        PointsLedger ledger = new PointsLedger();
        ledger.id = UUID.randomUUID();
        ledger.userId = userId;
        ledger.type = type;
        ledger.delta = delta;
        ledger.balanceAfter = balanceAfter;
        ledger.refType = refType;
        ledger.refId = refId;
        ledger.remark = remark;
        return ledger;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public PointsLedgerType getType() {
        return type;
    }

    public long getDelta() {
        return delta;
    }

    public long getBalanceAfter() {
        return balanceAfter;
    }

    public String getRefType() {
        return refType;
    }

    public UUID getRefId() {
        return refId;
    }

    public String getRemark() {
        return remark;
    }
}
