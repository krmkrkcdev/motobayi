package com.motobayi.catalog.domain;

import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.Money;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Yedek parça. Kodu distribütör verir (bayi parça açamaz).
 *
 * <p>Model uyumluluğu: parça ya belirli modellere uyar ({@code fitModelIds}) ya da evrenseldir
 * (motor yağı, sprey gibi her modelde kullanılan sarf malzemesi). Evrensel olmayan parça en az bir modele uymalı.
 */
public class Part {

    /** Türkiye'de kullanılan KDV oranları. */
    public static final Set<BigDecimal> ALLOWED_VAT_RATES =
            Set.of(new BigDecimal("0"), new BigDecimal("1"), new BigDecimal("10"), new BigDecimal("20"));

    private final UUID id;
    private final UUID distributorId;
    private final String code;
    private String name;
    private UUID partGroupId;
    private Unit unit;
    private Money listPrice;
    private BigDecimal vatRate;
    private boolean universal;
    private final Set<UUID> fitModelIds = new HashSet<>();
    private boolean active;
    private final long version;

    public Part(UUID id, UUID distributorId, String code, String name, UUID partGroupId, Unit unit, Money listPrice,
                BigDecimal vatRate, boolean universal, Set<UUID> fitModelIds, boolean active, long version) {
        this.id = Objects.requireNonNull(id);
        this.distributorId = Objects.requireNonNull(distributorId);
        this.code = code;
        this.name = name;
        this.partGroupId = partGroupId;
        this.unit = unit;
        this.listPrice = listPrice;
        this.vatRate = vatRate;
        this.universal = universal;
        this.fitModelIds.addAll(fitModelIds);
        this.active = active;
        this.version = version;
    }

    public static Part create(UUID distributorId, String code, PartDetails details) {
        Part p = new Part(UUID.randomUUID(), distributorId, Codes.require("part", code), null, null, null, null,
                null, false, Set.of(), true, 0);
        p.update(details);
        return p;
    }

    public void update(PartDetails d) {
        Objects.requireNonNull(d.partGroupId(), "partGroupId");
        Objects.requireNonNull(d.unit(), "unit");
        if (d.listPrice() == null || d.listPrice().isNegative()) {
            throw new DomainException("part.invalid-price", "Liste fiyatı negatif olamaz");
        }
        if (!d.listPrice().currency().equals(Money.TRY)) {
            throw new DomainException("part.currency-not-supported", "Liste fiyatı TRY olmalı");
        }
        if (d.vatRate() == null || ALLOWED_VAT_RATES.stream().noneMatch(r -> r.compareTo(d.vatRate()) == 0)) {
            throw new DomainException("part.invalid-vat-rate", "KDV oranı 0, 1, 10 veya 20 olmalı");
        }
        if (!d.universal() && (d.fitModelIds() == null || d.fitModelIds().isEmpty())) {
            throw new DomainException("part.fitment-required", "Evrensel olmayan parça en az bir modele uymalı");
        }
        this.name = Codes.requireName("part", d.name());
        this.partGroupId = d.partGroupId();
        this.unit = d.unit();
        this.listPrice = d.listPrice();
        this.vatRate = d.vatRate().stripTrailingZeros();
        this.universal = d.universal();
        this.fitModelIds.clear();
        if (!d.universal()) {
            this.fitModelIds.addAll(d.fitModelIds());
        }
        this.active = d.active();
    }

    public boolean fits(UUID modelId) {
        return universal || fitModelIds.contains(modelId);
    }

    /** KDV dahil fiyat. */
    public Money priceWithVat() {
        return listPrice.plus(listPrice.percentage(vatRate));
    }

    public UUID id() { return id; }
    public UUID distributorId() { return distributorId; }
    public String code() { return code; }
    public String name() { return name; }
    public UUID partGroupId() { return partGroupId; }
    public Unit unit() { return unit; }
    public Money listPrice() { return listPrice; }
    public BigDecimal vatRate() { return vatRate; }
    public boolean universal() { return universal; }
    public Set<UUID> fitModelIds() { return Collections.unmodifiableSet(fitModelIds); }
    public boolean active() { return active; }
    public long version() { return version; }

    public record PartDetails(String name, UUID partGroupId, Unit unit, Money listPrice, BigDecimal vatRate,
                              boolean universal, Set<UUID> fitModelIds, boolean active) {
    }
}
