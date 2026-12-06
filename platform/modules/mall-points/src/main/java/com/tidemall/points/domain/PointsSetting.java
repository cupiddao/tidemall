package com.tidemall.points.domain;

import com.tidemall.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** 积分域全局设置，单行 id=1。 */
@Entity
@Table(name = "setting", schema = "points")
public class PointsSetting extends BaseEntity {

    public static final int SINGLETON_ID = 1;

    @Id
    private Integer id;

    @Column(name = "monthly_rate_bps", nullable = false)
    private int monthlyRateBps;

    protected PointsSetting() {
    }

    public static PointsSetting initial() {
        PointsSetting setting = new PointsSetting();
        setting.id = SINGLETON_ID;
        setting.monthlyRateBps = 0;
        return setting;
    }

    public void changeMonthlyRate(int monthlyRateBps) {
        if (monthlyRateBps < 0 || monthlyRateBps > 10000) {
            throw new IllegalArgumentException("monthlyRateBps must be between 0 and 10000");
        }
        this.monthlyRateBps = monthlyRateBps;
    }

    public Integer getId() {
        return id;
    }

    public int getMonthlyRateBps() {
        return monthlyRateBps;
    }
}
