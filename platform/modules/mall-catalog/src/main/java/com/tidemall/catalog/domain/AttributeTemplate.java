package com.tidemall.catalog.domain;

import com.tidemall.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "attribute_template", schema = "catalog")
public class AttributeTemplate extends BaseEntity {

    @Id
    private UUID id;

    @Column(name = "category_id")
    private UUID categoryId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String type;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private List<String> options = new ArrayList<>();

    @Column(nullable = false)
    private boolean required;

    @Column(nullable = false)
    private int sort;

    @Column(nullable = false)
    private String status;

    protected AttributeTemplate() {
    }

    public static AttributeTemplate create(UUID categoryId, String name, String type, List<String> options,
                                           boolean required, int sort) {
        AttributeTemplate template = new AttributeTemplate();
        template.id = UUID.randomUUID();
        template.categoryId = categoryId;
        template.name = name;
        template.type = type;
        template.options = options == null ? new ArrayList<>() : new ArrayList<>(options);
        template.required = required;
        template.sort = sort;
        template.status = "ACTIVE";
        return template;
    }

    public void update(UUID categoryId, String name, String type, List<String> options,
                       Boolean required, Integer sort, String status) {
        if (categoryId != null) this.categoryId = categoryId;
        if (name != null) this.name = name;
        if (type != null) this.type = type;
        if (options != null) this.options = new ArrayList<>(options);
        if (required != null) this.required = required;
        if (sort != null) this.sort = sort;
        if (status != null) this.status = status;
    }

    public UUID getId() { return id; }
    public UUID getCategoryId() { return categoryId; }
    public String getName() { return name; }
    public String getType() { return type; }
    public List<String> getOptions() { return List.copyOf(options); }
    public boolean isRequired() { return required; }
    public int getSort() { return sort; }
    public String getStatus() { return status; }
}
