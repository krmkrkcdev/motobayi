package com.motobayi.support;

import java.util.UUID;

/** db/seed içindeki sentetik kullanıcı ve organizasyon ID'leri. */
public final class SeedUsers {

    public static final UUID PLATFORM_ADMIN = UUID.fromString("a0000000-0000-4000-8000-000000000001");
    public static final UUID ANADOLU_ADMIN = UUID.fromString("a0000000-0000-4000-8000-000000000011");
    public static final UUID KADIKOY_OWNER = UUID.fromString("a0000000-0000-4000-8000-000000000101");
    public static final UUID KADIKOY_TECHNICIAN = UUID.fromString("a0000000-0000-4000-8000-000000000103");
    public static final UUID EGE_ADMIN = UUID.fromString("a0000000-0000-4000-8000-000000000021");
    public static final UUID KADIKOY_WAREHOUSE = UUID.fromString("a0000000-0000-4000-8000-000000000104");
    public static final UUID BORNOVA_OWNER = UUID.fromString("a0000000-0000-4000-8000-000000000201");

    public static final UUID ORG_ANADOLU = UUID.fromString("c0000000-0000-4000-8000-000000000011");
    public static final UUID ORG_EGE = UUID.fromString("c0000000-0000-4000-8000-000000000021");
    public static final UUID ORG_KADIKOY = UUID.fromString("c0000000-0000-4000-8000-000000000101");
    public static final UUID ORG_BORNOVA = UUID.fromString("c0000000-0000-4000-8000-000000000201");
    public static final UUID ORG_CANKAYA = UUID.fromString("c0000000-0000-4000-8000-000000000301");

    public static final UUID ROLE_PLATFORM_ADMIN = UUID.fromString("b0000000-0000-4000-8000-000000000001");
    public static final UUID ROLE_TECHNICIAN = UUID.fromString("b0000000-0000-4000-8000-000000000006");

    private SeedUsers() {
    }
}
