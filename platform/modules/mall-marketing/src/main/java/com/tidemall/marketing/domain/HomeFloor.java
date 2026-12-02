package com.tidemall.marketing.domain;

import com.tidemall.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "home_floor", schema = "marketing")
public class HomeFloor extends BaseEntity {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true)
    private String code;

    @Column(nullable = false)
    private String title;

    private String subtitle;

    @Column(name = "floor_type", nullable = false)
    private String floorType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> config = new HashMap<>();

    @Column(nullable = false)
    private int sort;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MarketingStatus status;

    protected HomeFloor() {
    }

    public static HomeFloor create(String code, String title, String subtitle, String floorType,
                                   Map<String, Object> config, int sort) {
        HomeFloor floor = new HomeFloor();
        floor.id = UUID.randomUUID();
        floor.code = code;
        floor.title = title;
        floor.subtitle = subtitle;
        floor.floorType = floorType;
        floor.config = config == null ? new HashMap<>() : new HashMap<>(config);
        floor.sort = sort;
        floor.status = MarketingStatus.ACTIVE;
        return floor;
    }

    public UUID getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getTitle() {
        return title;
    }

    public String getSubtitle() {
        return subtitle;
    }

    public String getFloorType() {
        return floorType;
    }

    public Map<String, Object> getConfig() {
        return Map.copyOf(config);
    }

    public int getSort() {
        return sort;
    }

    public MarketingStatus getStatus() {
        return status;
    }
}
