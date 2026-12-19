package com.bprr.lms.media.internal;

import com.bprr.lms.shared.domain.BaseEntity;
import jakarta.persistence.*;

import java.util.UUID;

@Entity
@Table(name = "subtitles")
class Subtitle extends BaseEntity {
    @Column(name = "asset_id")
    private UUID assetId;
    private String language;
    private String label;
    @Column(name = "storage_key")
    private String storageKey;
    @Column(name = "is_default")
    private boolean isDefault;

    protected Subtitle() {}

    Subtitle(UUID assetId, String language, String label, String storageKey, boolean isDefault) {
        this.assetId = assetId;
        this.language = language;
        this.label = label;
        this.storageKey = storageKey;
        this.isDefault = isDefault;
    }

    UUID getAssetId() { return assetId; }
    String getLanguage() { return language; }
    String getLabel() { return label; }
    String getStorageKey() { return storageKey; }
    boolean isDefault() { return isDefault; }
}
