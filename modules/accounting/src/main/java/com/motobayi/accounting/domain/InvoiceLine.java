package com.motobayi.accounting.domain;

import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.Money;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

/**
 * Fatura satırı. Tutarlar satır bazında kuruşa yuvarlanır (önce net, sonra KDV); fatura toplamı yuvarlanmış satırların
 * toplamıdır. Böylece ekrandaki satırları toplayan kullanıcı faturadaki toplamı bulur.
 *
 * @param sourceLineId     kaynak belgedeki satır (iş emri satırı, garanti satırı, iade edilen fatura satırı)
 * @param returnedQuantity bu satırdan şimdiye kadar iade edilen miktar
 */
public record InvoiceLine(UUID id, String code, String description, BigDecimal quantity, Money unitPrice, BigDecimal vatRate,
                          UUID sourceLineId, BigDecimal returnedQuantity) {

    private static final BigDecimal MAX_VAT = BigDecimal.valueOf(100);

    public InvoiceLine {
        Objects.requireNonNull(id);
        if (description == null || description.isBlank()) {
            throw new DomainException("invoice.line-description-required", "Satır açıklaması zorunlu");
        }
        if (quantity == null || quantity.signum() <= 0) {
            throw new DomainException("invoice.invalid-quantity", "Miktar sıfırdan büyük olmalı");
        }
        if (unitPrice == null || unitPrice.isNegative()) {
            throw new DomainException("invoice.invalid-price", "Birim fiyat negatif olamaz");
        }
        if (vatRate == null || vatRate.signum() < 0 || vatRate.compareTo(MAX_VAT) > 0) {
            throw new DomainException("invoice.invalid-vat", "KDV oranı 0 ile 100 arasında olmalı");
        }
        returnedQuantity = returnedQuantity == null ? BigDecimal.ZERO : returnedQuantity;
        description = description.trim();
    }

    public static InvoiceLine of(String code, String description, BigDecimal quantity, Money unitPrice, BigDecimal vatRate,
                                 UUID sourceLineId) {
        return new InvoiceLine(UUID.randomUUID(), code, description, quantity, unitPrice, vatRate, sourceLineId, BigDecimal.ZERO);
    }

    public Money net() {
        return unitPrice.times(quantity);
    }

    public Money vat() {
        return net().percentage(vatRate);
    }

    public Money gross() {
        return net().plus(vat());
    }

    public BigDecimal returnable() {
        return quantity.subtract(returnedQuantity);
    }

    InvoiceLine withReturned(BigDecimal more) {
        if (more.signum() <= 0) {
            throw new DomainException("invoice.invalid-quantity", "İade miktarı sıfırdan büyük olmalı");
        }
        if (more.compareTo(returnable()) > 0) {
            throw new DomainException("invoice.return-exceeds",
                    "%s satırında iade edilebilecek miktar %s".formatted(description, returnable().stripTrailingZeros().toPlainString()));
        }
        return new InvoiceLine(id, code, description, quantity, unitPrice, vatRate, sourceLineId, returnedQuantity.add(more));
    }

    /** Aynı içerikte, yeni kimlikli satır (ayna faturada ve iadede kullanılır). */
    InvoiceLine copy(BigDecimal newQuantity, UUID newSourceLineId) {
        return new InvoiceLine(UUID.randomUUID(), code, description, newQuantity, unitPrice, vatRate, newSourceLineId, BigDecimal.ZERO);
    }
}
