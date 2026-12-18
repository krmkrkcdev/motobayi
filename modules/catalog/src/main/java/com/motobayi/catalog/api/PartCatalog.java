package com.motobayi.catalog.api;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * Stok, iş emri ve garanti modüllerinin parça bilgisine eriştiği tek nokta.
 * Kiracı kontrolü yapmaz: çağıran modül kendi kapsam kuralını uygular.
 */
public interface PartCatalog {

    /** Bulunamayan ID'ler sonuçta yer almaz. */
    Map<UUID, PartSummary> findAll(Collection<UUID> partIds);
}
