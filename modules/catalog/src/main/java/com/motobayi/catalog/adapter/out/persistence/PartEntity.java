package com.motobayi.catalog.adapter.out.persistence;

import com.motobayi.catalog.domain.Part;
import com.motobayi.catalog.domain.Unit;
import com.motobayi.shared.domain.Money;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "part")
class PartEntity {

    @Id
    private UUID id;
    private UUID distributorId;
    private String code;
    private String name;
    private UUID partGroupId;
    @Enumerated(EnumType.STRING)
    private Unit unit;
    private BigDecimal listPrice;
    private String currency;
    private BigDecimal vatRate;
    private boolean universal;
    private boolean active;
    private Instant updatedAt;
    @Version
    private Long version;

    /**
     * Uyumlu modeller. Varsayılan olarak tembel (lazy) yüklenir; bir sayfadaki 20 parçanın listesi
     * {@code default_batch_fetch_size} sayesinde parça başına değil, tek sorguda getirilir.
     */
    @ElementCollection
    @CollectionTable(name = "part_fitment", joinColumns = @JoinColumn(name = "part_id"))
    @Column(name = "model_id")
    private Set<UUID> fitModelIds = new HashSet<>();

    protected PartEntity() {
    }

    static PartEntity newFrom(Part p) {
        PartEntity e = new PartEntity();
        e.id = p.id();
        e.distributorId = p.distributorId();
        e.code = p.code();
        e.apply(p);
        return e;
    }

    void apply(Part p) {
        name = p.name();
        partGroupId = p.partGroupId();
        unit = p.unit();
        listPrice = p.listPrice().amount();
        currency = p.listPrice().currency().getCurrencyCode();
        vatRate = p.vatRate();
        universal = p.universal();
        active = p.active();
        updatedAt = Instant.now();
        fitModelIds.clear();
        fitModelIds.addAll(p.fitModelIds());
    }

    long version() {
        return version == null ? 0 : version;
    }

    Part toDomain() {
        return new Part(id, distributorId, code, name, partGroupId, unit,
                Money.of(listPrice, Currency.getInstance(currency)), vatRate.stripTrailingZeros(), universal,
                fitModelIds, active, version());
    }
}
