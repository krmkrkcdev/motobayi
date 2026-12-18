package com.motobayi.catalog.api;

import com.motobayi.shared.domain.Money;

import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;

/** Diğer modüllere açılan parça özeti (katalogun iç modeli değil). {@code listPrice} KDV hariçtir. */
public record PartSummary(UUID id, UUID distributorId, String code, String name, UUID partGroupId, String unit,
                          Money listPrice, BigDecimal vatRate, boolean universal, Set<UUID> fitModelIds, boolean active) {

    public PartSummary {
        fitModelIds = Set.copyOf(fitModelIds);
    }

    /** Parça bu modele takılabilir mi? Evrensel sarf malzemesi her modele uyar. */
    public boolean fits(UUID modelId) {
        return universal || fitModelIds.contains(modelId);
    }
}
