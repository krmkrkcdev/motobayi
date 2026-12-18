package com.motobayi.identity.domain;

/**
 * Bir sayfa üzerindeki yetki seviyesi. Seviyeler hiyerarşiktir:
 * APPROVE ⊃ EDIT ⊃ VIEW. Yani "onaylayabilen" düzenleyebilir ve görebilir.
 *
 * <p>Örnek: Distribütör garanti uzmanı, garanti başvuruları sayfasında APPROVE'a sahiptir.
 */
public enum PermissionLevel {
    VIEW, EDIT, APPROVE;

    public boolean includes(PermissionLevel other) {
        return this.ordinal() >= other.ordinal();
    }

    public static PermissionLevel max(PermissionLevel a, PermissionLevel b) {
        return a.ordinal() >= b.ordinal() ? a : b;
    }
}
