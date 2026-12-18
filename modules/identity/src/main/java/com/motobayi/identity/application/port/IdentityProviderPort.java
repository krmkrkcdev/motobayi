package com.motobayi.identity.application.port;

import java.util.UUID;

/**
 * Kimlik sağlayıcı (Keycloak) ile konuşan port. Uygulama Keycloak'a doğrudan bağımlı değildir:
 * testlerde sahte bir implementasyon kullanılır, ileride başka bir sağlayıcıya geçmek tek adapter işidir.
 */
public interface IdentityProviderPort {

    /** Kullanıcıyı oluşturur, geçici şifre atar (ilk girişte değiştirilmesi zorunlu) ve ID'sini döner. */
    UUID createUser(NewIdentity identity);

    /** Telafi (compensation) için: veritabanı kaydı başarısız olursa açılan kullanıcıyı geri siler. */
    void deleteUser(UUID id);

    void setEnabled(UUID id, boolean enabled);

    record NewIdentity(String username, String email, String firstName, String lastName, String temporaryPassword) {
    }
}
