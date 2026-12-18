package com.motobayi.catalog.domain;

import java.time.LocalDate;

/** Garanti değerlendirmesinin sonucu ve gerekçesi (kullanıcıya ve başvuruya yazılır). */
public record WarrantyDecision(boolean covered, Reason reason, LocalDate expiresOn, Integer maxKm, WarrantyRule appliedRule) {

    public enum Reason {
        COVERED, TIME_EXPIRED, KM_EXCEEDED, NO_RULE
    }
}
