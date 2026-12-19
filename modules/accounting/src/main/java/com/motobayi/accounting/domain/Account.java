package com.motobayi.accounting.domain;

import com.motobayi.shared.domain.DomainException;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Cari hesap. Her organizasyonun cari listesi kendinedir ({@code ownerId}): Kadıköy'ün "Anadolu Moto" carisi ile
 * Bornova'nınki iki ayrı kayıttır. Bakiye hesapta tutulmaz, cari hareketlerden hesaplanır.
 *
 * @param refId bağlı kayıt: organizasyon ya da iş emri müşterisi (elle açılan hesapta null)
 */
public record Account(UUID id, UUID ownerId, AccountKind kind, UUID refId, String code, String name, String taxNumber,
                      String phone, String email, Instant createdAt, long version) {

    public Account {
        Objects.requireNonNull(id);
        Objects.requireNonNull(ownerId);
        Objects.requireNonNull(kind);
    }

    /** Kullanıcının açtığı müşteri ya da tedarikçi carisi. */
    public static Account manual(UUID ownerId, AccountKind kind, String code, String name, String taxNumber, String phone,
                                 String email, Instant now) {
        if (kind.organization()) {
            throw new DomainException("account.organization-auto",
                    "Bayi ve distribütör carileri ilk faturada kendiliğinden açılır; elle açılamaz");
        }
        return new Account(UUID.randomUUID(), ownerId, kind, null, code, requireName(name), taxNumber(taxNumber),
                blankToNull(phone), blankToNull(email), now, 0);
    }

    /** Organizasyona ya da iş emri müşterisine bağlı cari (olaydan ya da ayna faturadan açılır). */
    public static Account linked(UUID ownerId, AccountKind kind, UUID refId, String code, String name, String taxNumber,
                                 String phone, String email, Instant now) {
        Objects.requireNonNull(refId);
        return new Account(UUID.randomUUID(), ownerId, kind, refId, code, requireName(name), taxNumber(taxNumber),
                blankToNull(phone), blankToNull(email), now, 0);
    }

    /** Elle açılmış carinin bilgileri değişebilir; bağlı carinin bilgisi kaynağından gelir. */
    public Account update(String name, String taxNumber, String phone, String email) {
        if (refId != null) {
            throw new DomainException("account.linked-readonly",
                    "Bu cari bir organizasyona ya da müşteriye bağlı; bilgisi kaynağından güncellenir");
        }
        return new Account(id, ownerId, kind, refId, code, requireName(name), taxNumber(taxNumber), blankToNull(phone),
                blankToNull(email), createdAt, version);
    }

    /** Bağlı carinin adını kaynaktaki güncel adla eşitler (ör. müşteri adı düzeltilmiş). */
    public Account syncFromSource(String name, String taxNumber) {
        return new Account(id, ownerId, kind, refId, code, requireName(name), taxNumber(taxNumber), phone, email, createdAt, version);
    }

    public boolean sameAs(Account other) {
        return Objects.equals(name, other.name) && Objects.equals(taxNumber, other.taxNumber);
    }

    private static String requireName(String name) {
        if (name == null || name.isBlank()) {
            throw new DomainException("account.name-required", "Cari adı zorunlu");
        }
        return name.trim().replaceAll("\\s+", " ");
    }

    /** VKN 10 hane, TCKN 11 hane. Boş olabilir (bireysel müşteride çoğu zaman yoktur). */
    static String taxNumber(String raw) {
        String t = blankToNull(raw);
        if (t != null && !t.matches("\\d{10,11}")) {
            throw new DomainException("account.invalid-tax-number", "Vergi numarası 10, TC kimlik no 11 haneli olmalı");
        }
        return t;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
