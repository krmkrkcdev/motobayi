package com.motobayi.catalog.domain;

import com.motobayi.shared.domain.DomainException;

import java.util.Objects;
import java.util.UUID;

/** Motosiklet modeli. İşçilik süreleri, parça uyumluluğu ve garanti kuralları modele bağlıdır. */
public class VehicleModel {

    private final UUID id;
    private final UUID brandId;
    private final String code;
    private String name;
    private VehicleCategory category;
    private Integer engineCc;
    private boolean active;
    private final long version;

    public VehicleModel(UUID id, UUID brandId, String code, String name, VehicleCategory category,
                        Integer engineCc, boolean active, long version) {
        this.id = Objects.requireNonNull(id);
        this.brandId = Objects.requireNonNull(brandId);
        this.code = code;
        this.name = name;
        this.category = category;
        this.engineCc = engineCc;
        this.active = active;
        this.version = version;
    }

    public static VehicleModel create(UUID brandId, String code, String name, VehicleCategory category, Integer engineCc) {
        VehicleModel m = new VehicleModel(UUID.randomUUID(), brandId, Codes.require("model", code), null, null, null, true, 0);
        m.update(name, category, engineCc, true);
        return m;
    }

    /** Elektrikli modellerde motor hacmi olmaz; diğerlerinde 49-2000 cc aralığında olmalı. */
    public void update(String name, VehicleCategory category, Integer engineCc, boolean active) {
        Objects.requireNonNull(category, "category");
        if (category == VehicleCategory.ELECTRIC && engineCc != null) {
            throw new DomainException("model.electric-has-no-cc", "Elektrikli modelde motor hacmi girilmez");
        }
        if (category != VehicleCategory.ELECTRIC && (engineCc == null || engineCc < 49 || engineCc > 2000)) {
            throw new DomainException("model.invalid-cc", "Motor hacmi 49-2000 cc arasında olmalı");
        }
        this.name = Codes.requireName("model", name);
        this.category = category;
        this.engineCc = engineCc;
        this.active = active;
    }

    public UUID id() { return id; }
    public UUID brandId() { return brandId; }
    public String code() { return code; }
    public String name() { return name; }
    public VehicleCategory category() { return category; }
    public Integer engineCc() { return engineCc; }
    public boolean active() { return active; }
    public long version() { return version; }
}
