package com.motobayi.warranty.domain;

import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.Money;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

/**
 * Başvurunun bir satırı: iş emrindeki garanti satırının kopyası ve distribütörün o satır için kararı.
 *
 * @param approvedNet karar verilince onaylanan KDV hariç tutar (tam onayda talep edilenin tamamı, redde sıfır)
 */
public record ClaimLine(UUID id, UUID workOrderLineId, Type type, String code, String name, BigDecimal quantity,
                        Money unitPrice, BigDecimal vatRate, UUID partGroupId, Coverage coverage,
                        Decision decision, Money approvedNet, String decisionNote) {

    public enum Type { LABOR, PART }

    public enum Decision { APPROVED, PARTIAL, REJECTED }

    public ClaimLine {
        Objects.requireNonNull(id);
        Objects.requireNonNull(type);
        Objects.requireNonNull(quantity);
        Objects.requireNonNull(unitPrice);
        Objects.requireNonNull(vatRate);
        Objects.requireNonNull(coverage);
    }

    /** Talep edilen KDV hariç tutar. */
    public Money claimedNet() {
        return unitPrice.times(quantity);
    }

    public Money claimedVat() {
        return claimedNet().percentage(vatRate);
    }

    public Money approvedVat() {
        return approvedNet == null ? null : approvedNet.percentage(vatRate);
    }

    /**
     * Satır kararı. Kısmi onayda tutar talep edilenden küçük ve sıfırdan büyük olmalı; kısmi onay ve redde gerekçe
     * zorunlu: bayi neden eksik ödendiğini bilmeli.
     */
    ClaimLine decide(Decision newDecision, BigDecimal partialAmount, String note) {
        Objects.requireNonNull(newDecision);
        String text = note == null || note.isBlank() ? null : note.trim();
        Money approved = switch (newDecision) {
            case APPROVED -> claimedNet();
            case REJECTED -> Money.zero(unitPrice.currency());
            case PARTIAL -> {
                if (partialAmount == null) {
                    throw new DomainException("claim.partial-amount-required", code + ": kısmi onay için onaylanan tutarı girin");
                }
                Money amount = Money.of(partialAmount, unitPrice.currency());
                if (amount.isNegative() || amount.isZero() || amount.compareTo(claimedNet()) >= 0) {
                    throw new DomainException("claim.partial-amount-invalid",
                            code + ": kısmi onay tutarı sıfırdan büyük ve talep edilenden (" + claimedNet().amount() + ") küçük olmalı");
                }
                yield amount;
            }
        };
        if (newDecision != Decision.APPROVED && text == null) {
            throw new DomainException("claim.decision-note-required", code + ": kısmi onay ve redde gerekçe zorunlu");
        }
        return new ClaimLine(id, workOrderLineId, type, code, name, quantity, unitPrice, vatRate, partGroupId, coverage,
                newDecision, approved, text);
    }
}
