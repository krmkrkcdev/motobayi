package com.motobayi.catalog.domain;

import java.util.Objects;
import java.util.UUID;

/** Marka. Her marka tek bir distribütöre aittir. */
public class Brand {

    private final UUID id;
    private final UUID distributorId;
    private final String code;
    private String name;
    private boolean active;
    private final long version;

    public Brand(UUID id, UUID distributorId, String code, String name, boolean active, long version) {
        this.id = Objects.requireNonNull(id);
        this.distributorId = Objects.requireNonNull(distributorId);
        this.code = code;
        this.name = name;
        this.active = active;
        this.version = version;
    }

    public static Brand create(UUID distributorId, String code, String name) {
        return new Brand(UUID.randomUUID(), distributorId, Codes.require("brand", code), Codes.requireName("brand", name), true, 0);
    }

    public void update(String name, boolean active) {
        this.name = Codes.requireName("brand", name);
        this.active = active;
    }

    public UUID id() { return id; }
    public UUID distributorId() { return distributorId; }
    public String code() { return code; }
    public String name() { return name; }
    public boolean active() { return active; }
    public long version() { return version; }
}
