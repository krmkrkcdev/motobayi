package com.motobayi.catalog.domain;

import java.util.Objects;
import java.util.UUID;

/** Parça grubu (fren, motor, elektrik...). Garanti kuralları grup bazında farklılaşabilir. */
public record PartGroup(UUID id, UUID distributorId, String code, String name) {

    public PartGroup {
        Objects.requireNonNull(id);
        Objects.requireNonNull(distributorId);
    }

    public static PartGroup create(UUID distributorId, String code, String name) {
        return new PartGroup(UUID.randomUUID(), distributorId, Codes.require("part-group", code), Codes.requireName("part-group", name));
    }
}
