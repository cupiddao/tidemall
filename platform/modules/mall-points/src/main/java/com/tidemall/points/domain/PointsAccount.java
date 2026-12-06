package com.tidemall.points.domain;

import com.tidemall.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "account", schema = "points")
public class PointsAccount extends BaseEntity {

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Column(nullable = false)
    private long balance;

    @Column(name = "earned_total", nullable = false)
    private long earnedTotal;

    @Column(name = "spent_total", nullable = false)
    private long spentTotal;

    protected PointsAccount() {
    }

    private PointsAccount(UUID userId) {
        this.userId = userId;
        this.balance = 0;
        this.earnedTotal = 0;
        this.spentTotal = 0;
    }

    public static PointsAccount open(UUID userId) {
        return new PointsAccount(userId);
    }

    public void credit(long points) {
        if (points <= 0) {
            throw new IllegalArgumentException("points to credit must be positive");
        }
        this.balance = Math.addExact(balance, points);
        this.earnedTotal = Math.addExact(earnedTotal, points);
    }

    public void debit(long points) {
        if (points <= 0) {
            throw new IllegalArgumentException("points to debit must be positive");
        }
        if (balance < points) {
            throw new IllegalStateException("insufficient points");
        }
        this.balance -= points;
        this.spentTotal = Math.addExact(spentTotal, points);
    }

    /** 售后退款：退回余额并冲减累计消耗，不计入累计获得。 */
    public void refund(long points) {
        if (points <= 0) {
            throw new IllegalArgumentException("points to refund must be positive");
        }
        this.balance = Math.addExact(balance, points);
        this.spentTotal = Math.max(0, spentTotal - points);
    }

    public UUID getUserId() {
        return userId;
    }

    public long getBalance() {
        return balance;
    }

    public long getEarnedTotal() {
        return earnedTotal;
    }

    public long getSpentTotal() {
        return spentTotal;
    }
}
