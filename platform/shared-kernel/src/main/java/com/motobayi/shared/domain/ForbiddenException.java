package com.motobayi.shared.domain;

/**
 * Çağıranın kimliği doğrulanmış ama bu kayıt/işlem üzerinde yetkisi yok (ör. başka bayinin kullanıcısı).
 * Sayfa bazlı yetki Spring Security'de kontrol edilir; bu ise veri (kiracı) bazlı yetkidir. Web'de HTTP 403.
 */
public class ForbiddenException extends DomainException {

    public ForbiddenException(String code, String message) {
        super(code, message);
    }
}
