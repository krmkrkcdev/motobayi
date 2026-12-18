package com.motobayi.catalog.api;

import com.motobayi.shared.domain.Money;

import java.util.UUID;

/** Diğer modüllere açılan parça özeti (katalogun iç modeli değil). */
public record PartSummary(UUID id, UUID distributorId, String code, String name, String unit, Money listPrice, boolean active) {
}
