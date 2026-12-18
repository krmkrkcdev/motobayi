package com.motobayi.shared.domain;

/**
 * İstemcinin elindeki kayıt sürümü güncel değil: kullanıcı ekranı açtıktan sonra başkası kaydı değiştirmiş.
 * Değişikliği sessizce ezmek yerine reddederiz (optimistic locking). Web'de HTTP 409.
 */
public class ConcurrencyConflictException extends DomainException {

    public ConcurrencyConflictException(String resource, Object id) {
        super("concurrency.conflict",
                "%s (%s) siz düzenlerken başkası tarafından değiştirildi. Yenileyip tekrar deneyin.".formatted(resource, id));
    }
}
