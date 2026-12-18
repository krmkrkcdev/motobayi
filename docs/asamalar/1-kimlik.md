# Aşama 1: Kimlik ve yetkilendirme (identity)

## Amaç
Üç soruyu cevaplamak:
1. **Kim?** Kimlik doğrulama.
2. **Hangi ekranı kullanabilir?** Sayfa yetkisi.
3. **Hangi kaydı görebilir?** Kiracı kapsamı.

Platform birden fazla distribütöre ve onların bayilerine hizmet eder (çok kiracılı yapı).

## Ne yapıldı
- **Organizasyon modeli.**
  - Türler: `PLATFORM`, `DISTRIBUTOR`, `DEALER`.
  - Bir bayi birden fazla distribütörle çalışabilir (`dealer_distributor`).
- **Keycloak girişi.**
  - Frontend OIDC (Authorization Code + PKCE) ile oturum açar.
  - Backend gelen JWT'yi doğrular (resource server) ve sunucuda oturum tutmaz.
- **Rol → sayfa yetkisi.**
  - 16 sayfa ve 8 sistem rolü tanımlandı.
  - Seviyeler `VIEW ⊂ EDIT ⊂ APPROVE`.
  - Spring Security'ye `SAYFA:SEVİYE` authority'leri olarak verilir.
  - Menü de aynı veriden üretilir (`GET /api/v1/me`).
- **Yönetim ekranları:**
  - **Organizasyonlar.**
  - **Kullanıcılar.** Kullanıcı açılınca Keycloak'ta da oluşturulur. Veritabanı kaydı başarısız olursa Keycloak kaydı geri silinir.
  - **Roller ve Yetkiler.** Matris görünümü; değişiklik anında etkili olur.
- **Önbellek:** kullanıcı ve yetki çözümlemesi Redis'te tutulur (10 dk). Rol değişince commit'ten sonra temizlenir.
- **Kiracı kapsamı (`Actor`):**
  - platform her şeyi görür;
  - distribütör kendisini ve bağlı bayilerini;
  - bayi yalnızca kendisini.
- **Diğer modüllere açılan API:** `identity.api.CurrentUser`, `CurrentUserProvider`. 2. aşamada `OrganizationDirectory` eklendi.
- **Sentetik veri:** 2 distribütör, 6 bayi ve test kullanıcıları. Hepsinin şifresi `Test1234!`; liste README'de.

## Kararlar
- Ayrıntı: [ADR-0008](../adr/0008-kimlik-ve-yetkilendirme.md).
- **Roller Keycloak'ta değil bizim veritabanımızda.**
  - Rol → sayfa eşlemesi bir iş kuralı ve ekrandan değiştirilebilmeli.
  - Token'a gömülse değişiklik ancak token yenilenince (dakikalar sonra) etkili olurdu.
- **Sayfa yetkisi ile kiracı kuralı ayrı:** ilki controller'da, ikincisi domain'de kontrol edilir.
- **Yetki yükseltme koruması:** rol ataması organizasyon türüyle sınırlı. Bayi sahibi kendi kullanıcısına platform rolü veremez.
- **Eşzamanlı düzenleme:** rol düzenlemede sürüm (optimistic lock) kullanılır. Eski sürümle gelen istek 409 alır.
- **Türkçe sıralama:** ICU `tr-TR` collation kullanıldı (V0102). "Çankaya", "C"den sonra ve "D"den önce gelir.

## Testler
- `IdentityIT` (16 test) şunları kanıtlıyor:
  - token yoksa, sahteyse ya da bilinmeyen kullanıcıya aitse 401;
  - teknisyen yalnızca kendi sayfalarını görür;
  - bayi sahibi başka bayinin kullanıcılarını listeleyemez ve platform rolü veremez;
  - distribütör yalnızca bağlı bayilerini görür;
  - yetki değişikliği anında etkili olur;
  - eski sürümle güncelleme 409 alır;
  - sistem rolleri silinemez.
- Birim testleri (11): etkin yetki hesaplama (`EffectivePermissions`), rol ve kullanıcı kuralları.

## Nasıl denenir
1. http://localhost:15173 adresinde `admin` (platform) ile giriş yap. "Roller ve Yetkiler" ekranından bir role sayfa ekle.
2. O role sahip kullanıcıyla giriş yap: menü hemen değişir.
3. `kadikoy.sahip` ile giriş yap: yalnızca Kadıköy kullanıcıları görünür.

## Bilinen sınırlar
- PostgreSQL Row-Level Security (veritabanı seviyesinde kiracı izolasyonu) henüz yok. Bugün izolasyon uygulama katmanında; 8. aşamada değerlendirilecek.
- Redis çökerse ne olacağı (önbelleksiz çalışma) 8. aşamaya bırakıldı.

## Öğrenilenler
- **Kimlik doğrulama ile yetkilendirme farklıdır:** Keycloak "kimsin?" sorusunu, uygulama "ne yapabilirsin?" sorusunu cevaplar.
- **Stateless JWT:** sunucu oturum tutmaz, her istekte imzayı doğrular. Ölçeklemek kolaylaşır, ama pasif kullanıcıyı anında durdurmak için ek kontrol gerekir (önbellek + her istekte kullanıcı durumu).
- **Telafi işlemi (compensation):** iki sistemi (Keycloak ve veritabanı) tek transaction'a sokamayız. Biri başarısız olursa diğerini geri alırız.
- **Transaction-aware cache:** cache commit'ten önce temizlenirse eski veri cache'e geri yazılabilir.
