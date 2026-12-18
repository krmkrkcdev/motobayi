package com.motobayi.identity.domain;

import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.OrganizationType;

import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/** Kiracı: platform, distribütör ya da bayi. */
public class Organization {

    private static final Pattern CODE = Pattern.compile("^[A-Z0-9-]{2,30}$");

    private final UUID id;
    private final OrganizationType type;
    private final String code;
    private final String name;
    private final String taxNumber;
    private final String city;
    private final boolean active;

    public Organization(UUID id, OrganizationType type, String code, String name,
                        String taxNumber, String city, boolean active) {
        this.id = Objects.requireNonNull(id);
        this.type = Objects.requireNonNull(type);
        this.code = code;
        this.name = name;
        this.taxNumber = taxNumber;
        this.city = city;
        this.active = active;
    }

    public static Organization create(OrganizationType type, String code, String name, String taxNumber, String city) {
        if (type == OrganizationType.PLATFORM) {
            throw new DomainException("organization.platform-not-creatable", "Yeni platform organizasyonu açılamaz");
        }
        if (code == null || !CODE.matcher(code).matches()) {
            throw new DomainException("organization.invalid-code",
                    "Kod büyük harf, rakam ve tireden oluşmalı (2-30 karakter): " + code);
        }
        if (taxNumber != null && !taxNumber.isBlank() && !taxNumber.matches("\\d{10,11}")) {
            throw new DomainException("organization.invalid-tax-number", "Vergi/TC kimlik numarası 10-11 haneli olmalı");
        }
        return new Organization(UUID.randomUUID(), type, code, name.trim(), taxNumber, city, true);
    }

    /** Bayi ↔ distribütör bağlantısının iki tarafı doğru türde olmalı. */
    public static void requireDealerDistributorPair(Organization dealer, Organization distributor) {
        if (dealer.type != OrganizationType.DEALER || distributor.type != OrganizationType.DISTRIBUTOR) {
            throw new DomainException("organization.invalid-link",
                    "Bağlantı yalnızca bayi ile distribütör arasında kurulabilir");
        }
    }

    public UUID id() { return id; }
    public OrganizationType type() { return type; }
    public String code() { return code; }
    public String name() { return name; }
    public String taxNumber() { return taxNumber; }
    public String city() { return city; }
    public boolean active() { return active; }
}
