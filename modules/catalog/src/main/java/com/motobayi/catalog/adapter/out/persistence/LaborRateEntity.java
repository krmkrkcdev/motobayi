package com.motobayi.catalog.adapter.out.persistence;

import com.motobayi.catalog.domain.LaborRate;
import com.motobayi.shared.domain.Money;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Currency;
import java.util.UUID;

/** Ücret kayıtları yalnızca eklenir, güncellenmez ({@code @Immutable}: Hibernate UPDATE üretmez). */
@Entity
@Immutable
@Table(name = "labor_rate")
class LaborRateEntity {

    @Id
    private UUID id;
    private UUID distributorId;
    private UUID dealerId;
    private BigDecimal hourlyRate;
    private String currency;
    private LocalDate validFrom;

    protected LaborRateEntity() {
    }

    static LaborRateEntity from(LaborRate r) {
        LaborRateEntity e = new LaborRateEntity();
        e.id = r.id();
        e.distributorId = r.distributorId();
        e.dealerId = r.dealerId();
        e.hourlyRate = r.hourlyRate().amount();
        e.currency = r.hourlyRate().currency().getCurrencyCode();
        e.validFrom = r.validFrom();
        return e;
    }

    LaborRate toDomain() {
        return new LaborRate(id, distributorId, dealerId, Money.of(hourlyRate, Currency.getInstance(currency)), validFrom);
    }
}
