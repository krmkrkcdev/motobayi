package com.motobayi.catalog.application;

import com.motobayi.catalog.api.PartCatalog;
import com.motobayi.catalog.api.PartSummary;
import com.motobayi.catalog.application.port.PartRepository;
import com.motobayi.catalog.domain.Part;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
class PartCatalogApi implements PartCatalog {

    private final PartRepository parts;

    PartCatalogApi(PartRepository parts) {
        this.parts = parts;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, PartSummary> findAll(Collection<UUID> partIds) {
        return parts.findAllById(partIds).stream()
                .map(PartCatalogApi::summary)
                .collect(Collectors.toMap(PartSummary::id, Function.identity()));
    }

    private static PartSummary summary(Part p) {
        return new PartSummary(p.id(), p.distributorId(), p.code(), p.name(), p.partGroupId(), p.unit().name(), p.listPrice(),
                p.vatRate(), p.universal(), p.fitModelIds(), p.active());
    }
}
