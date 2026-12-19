package com.motobayi.warranty.domain;

/**
 * Garanti başvurusunun durumu.
 * <pre>
 * DRAFT ─ gönder ─→ SUBMITTED ─ karar ─→ APPROVED | PARTIALLY_APPROVED | REJECTED
 *                     ↑    │
 *              yanıtla│    │ek bilgi iste
 *                     └─ INFO_REQUESTED
 * </pre>
 */
public enum ClaimStatus {
    DRAFT, SUBMITTED, INFO_REQUESTED, APPROVED, PARTIALLY_APPROVED, REJECTED;

    public boolean decided() {
        return this == APPROVED || this == PARTIALLY_APPROVED || this == REJECTED;
    }
}
