package com.tidemall.catalog.domain;

import com.tidemall.common.core.BizException;
import com.tidemall.common.persistence.BaseEntity;
import com.tidemall.catalog.api.CatalogErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "category", schema = "catalog")
public class Category extends BaseEntity {

    public static final int MAX_LEVEL = 3;

    @Id
    private UUID id;

    @Column(name = "parent_id")
    private UUID parentId;

    @Column(nullable = false)
    private String name;

    @Column(name = "icon_url")
    private String iconUrl;

    @Column(nullable = false)
    private int sort;

    @Column(nullable = false)
    private short level;

    @Column(nullable = false)
    private String path;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CategoryStatus status;

    protected Category() {
    }

    public static Category create(UUID parentId, String parentPath, String name, String iconUrl,
                                  int sort, int level) {
        if (level < 1 || level > MAX_LEVEL) {
            throw new BizException(CatalogErrorCode.CATEGORY_LEVEL_EXCEEDED,
                    "category level must be between 1 and " + MAX_LEVEL);
        }
        Category category = new Category();
        category.id = UUID.randomUUID();
        category.parentId = parentId;
        category.level = (short) level;
        category.path = parentPath == null || parentPath.isBlank()
                ? category.id.toString()
                : parentPath + "/" + category.id;
        category.name = name;
        category.iconUrl = iconUrl;
        category.sort = sort;
        category.status = CategoryStatus.ACTIVE;
        return category;
    }

    public void update(String name, String iconUrl, Integer sort, CategoryStatus status) {
        if (name != null) {
            this.name = name;
        }
        if (iconUrl != null) {
            this.iconUrl = iconUrl;
        }
        if (sort != null) {
            this.sort = sort;
        }
        if (status != null) {
            this.status = status;
        }
    }

    public boolean isActive() {
        return status == CategoryStatus.ACTIVE;
    }

    public UUID getId() {
        return id;
    }

    public UUID getParentId() {
        return parentId;
    }

    public String getName() {
        return name;
    }

    public String getIconUrl() {
        return iconUrl;
    }

    public int getSort() {
        return sort;
    }

    public int getLevel() {
        return level;
    }

    public String getPath() {
        return path;
    }

    public CategoryStatus getStatus() {
        return status;
    }
}
