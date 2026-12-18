package com.motobayi.catalog.domain;

import com.motobayi.shared.domain.DomainException;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * İşçilik operasyonu (ör. "Ön fren balatası değişimi") ve standart süresi.
 *
 * <p>Süre modele göre değişebilir: 125 cc scooter'da 0,5 saat süren iş, büyük bir adventure modelde
 * 1,2 saat sürebilir. Modele özel süre tanımlı değilse varsayılan süre geçerlidir. Bu "flat rate"
 * yaklaşımıyla müşteriye teknisyenin gerçek harcadığı süre değil, standart süre faturalanır.
 */
public class LaborOperation {

    private static final BigDecimal MAX_HOURS = new BigDecimal("100");

    private final UUID id;
    private final UUID distributorId;
    private final String code;
    private String name;
    private BigDecimal defaultHours;
    private final Map<UUID, BigDecimal> hoursByModel = new HashMap<>();
    private boolean active;
    private final long version;

    public LaborOperation(UUID id, UUID distributorId, String code, String name, BigDecimal defaultHours,
                          Map<UUID, BigDecimal> hoursByModel, boolean active, long version) {
        this.id = Objects.requireNonNull(id);
        this.distributorId = Objects.requireNonNull(distributorId);
        this.code = code;
        this.name = name;
        this.defaultHours = defaultHours;
        this.hoursByModel.putAll(hoursByModel);
        this.active = active;
        this.version = version;
    }

    public static LaborOperation create(UUID distributorId, String code, String name, BigDecimal defaultHours) {
        LaborOperation op = new LaborOperation(UUID.randomUUID(), distributorId, Codes.require("labor", code), null,
                null, Map.of(), true, 0);
        op.update(name, defaultHours, Map.of(), true);
        return op;
    }

    public void update(String name, BigDecimal defaultHours, Map<UUID, BigDecimal> modelHours, boolean active) {
        requireValidHours(defaultHours);
        modelHours.values().forEach(LaborOperation::requireValidHours);
        this.name = Codes.requireName("labor", name);
        this.defaultHours = defaultHours;
        this.hoursByModel.clear();
        this.hoursByModel.putAll(modelHours);
        this.active = active;
    }

    public BigDecimal hoursFor(UUID modelId) {
        return hoursByModel.getOrDefault(modelId, defaultHours);
    }

    private static void requireValidHours(BigDecimal hours) {
        if (hours == null || hours.signum() <= 0 || hours.compareTo(MAX_HOURS) > 0) {
            throw new DomainException("labor.invalid-hours", "Standart süre 0'dan büyük ve en fazla 100 saat olmalı");
        }
    }

    public UUID id() { return id; }
    public UUID distributorId() { return distributorId; }
    public String code() { return code; }
    public String name() { return name; }
    public BigDecimal defaultHours() { return defaultHours; }
    public Map<UUID, BigDecimal> hoursByModel() { return Collections.unmodifiableMap(hoursByModel); }
    public boolean active() { return active; }
    public long version() { return version; }
}
