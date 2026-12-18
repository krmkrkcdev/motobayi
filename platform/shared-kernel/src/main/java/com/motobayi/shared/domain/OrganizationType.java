package com.motobayi.shared.domain;

/**
 * Kiracı türü. Tüm modüller veriyi bu ayrıma göre kapsar (kim neyi görür),
 * bu yüzden identity modülüne değil shared kernel'a aittir.
 */
public enum OrganizationType {
    /** Platformu işleten taraf (sistem yöneticileri). */
    PLATFORM,
    /** Marka sahibi / ithalatçı. Katalog, fiyat ve garanti kurallarını belirler. */
    DISTRIBUTOR,
    /** Servis ve yedek parça satışı yapan bayi. */
    DEALER
}
