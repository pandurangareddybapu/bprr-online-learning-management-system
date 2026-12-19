package com.bprr.lms.catalog.internal;

import com.bprr.lms.shared.domain.BaseEntity;
import jakarta.persistence.*;

import java.util.UUID;

@Entity
@Table(name = "categories")
class Category extends BaseEntity {
    private String slug;
    private String name;
    @Column(name = "parent_id")
    private UUID parentId;
    @Column(name = "sort_order")
    private int sortOrder;

    protected Category() {}

    Category(String slug, String name, UUID parentId, int sortOrder) {
        this.slug = slug;
        this.name = name;
        this.parentId = parentId;
        this.sortOrder = sortOrder;
    }

    void update(String name, int sortOrder) {
        this.name = name;
        this.sortOrder = sortOrder;
    }

    String getSlug() { return slug; }
    String getName() { return name; }
    UUID getParentId() { return parentId; }
    int getSortOrder() { return sortOrder; }
}
