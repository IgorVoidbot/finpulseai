package com.finpulse.portfolio;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Item do catálogo curado (somente leitura pela aplicação; populado via Flyway). */
@Entity
@Table(name = "asset_catalog")
public class Asset {

    @Id
    @Column(length = 20)
    private String ticker;

    @Column(nullable = false, length = 120)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "asset_class", nullable = false, length = 20)
    private AssetClass assetClass;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private AssetKind kind;

    @Column(nullable = false, length = 40)
    private String sector;

    @Column(nullable = false, length = 300)
    private String description;

    @Column(nullable = false)
    private short priority;

    @Column(nullable = false)
    private boolean active;

    protected Asset() {
    }

    public String getTicker() {
        return ticker;
    }

    public String getName() {
        return name;
    }

    public AssetClass getAssetClass() {
        return assetClass;
    }

    public AssetKind getKind() {
        return kind;
    }

    public String getSector() {
        return sector;
    }

    public String getDescription() {
        return description;
    }

    public short getPriority() {
        return priority;
    }

    public boolean isActive() {
        return active;
    }
}
