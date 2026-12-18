# ADR-0008: Kimlik doğrulama, yetkilendirme ve kiracı kapsamı

- **Durum:** Kabul edildi
- **Tarih:** 2026-12-18

## Bağlam
- Kullanıcılar üç tür organizasyondan gelir: platform, distribütör, bayi.
- Yönetici, rollere **hangi sayfaları hangi seviyede** kullanabileceklerini bir ekrandan atayabilmeli.
- Bir bayi, başka bir bayinin verisini hiçbir koşulda görmemeli.
- Şifre yönetimi (sıfırlama, ilk girişte değiştirme, kilitleme) sıfırdan yazılmamalı.

## Karar

### 1. Kimlik doğrulama: Keycloak + OAuth2/OIDC + JWT
- Frontend, **Authorization Code + PKCE** akışıyla Keycloak'ta oturum açar. Şifre uygulamamıza hiç gelmez.
- Backend bir **resource server**'dır: JWT imzasını Keycloak'ın açık anahtarlarıyla (JWKS) doğrular,
  `iss` alanını kontrol eder. Sunucuda oturum tutulmaz (stateless).
- Kullanıcının Keycloak ID'si (`sub`) ile bizim `app_user.id` aynıdır. Kullanıcı admin ekranından
  açıldığında backend, Keycloak Admin API ile kullanıcıyı oluşturur (yalnızca kullanıcı yönetme yetkili
  bir servis hesabıyla). Veritabanı kaydı başarısız olursa Keycloak kaydı geri silinir (telafi işlemi).

### 2. Yetkilendirme: roller ve sayfa yetkileri uygulama veritabanında
- Keycloak "kim olduğunu" söyler. "Ne yapabileceği" bizim veritabanımızdadır: `role`,
  `role_page_permission (rol, sayfa, seviye)`, `user_role`.
- Seviyeler hiyerarşiktir: `APPROVE ⊃ EDIT ⊃ VIEW`. Spring Security'ye `SAYFA:SEVİYE` authority'leri
  olarak verilir, controller'larda `@PreAuthorize("hasAuthority('ADMIN_USERS:EDIT')")` ile kontrol edilir.
- Menü de aynı veriden üretilir (`GET /api/v1/me`). Frontend'deki gizleme sadece kullanıcı deneyimi içindir;
  asıl kontrol her API çağrısında backend'dedir.

**Neden rolleri Keycloak'ta tutmadık?** Rol → sayfa eşlemesi bir iş kuralıdır ve admin ekranından
değiştirilebilmesi gerekir. Keycloak rolleri token'a gömülür; yetki değişikliği ancak token
yenilenince (dakikalar sonra) etkili olurdu. Bizim modelde değişiklik **anında** etkilidir.

### 3. Önbellek: Redis
- JWT → kullanıcı + organizasyon + yetkiler çözümlemesi her istekte gerekir; sonucu Redis'te tutarız (TTL 10 dk).
- Rol ya da kullanıcı değişince `@CacheEvict` ile temizlenir. Cache **transaction-aware**'dir: temizleme
  commit'ten sonra yapılır, yoksa commit öncesi okunan eski veri cache'e geri yazılabilirdi.
- Paylaşılan (Redis) cache seçildi, çünkü uygulama birden fazla kopya çalıştığında yerel bir cache'teki
  temizleme diğer kopyalara ulaşmazdı.
- Pasif yapılan kullanıcının elindeki geçerli token da bir sonraki istekte 401 alır.

### 4. Kiracı (veri) kapsamı
- Sayfa yetkisi "bu ekranı kullanabilir mi?" sorusunu, kiracı kuralı ise "bu kaydı görebilir mi?"
  sorusunu cevaplar. İkincisi domain katmanındadır (`Actor`): platform her şeyi, distribütör kendisini
  ve bağlı bayilerini, bayi kendisini görür/yönetir.
- Rol ataması organizasyon türüyle sınırlıdır: bayi sahibi kendi kullanıcısına platform rolü veremez
  (yetki yükseltme koruması).
- Bayi verisi taşıyan tablolar (stok, iş emri, ...) geldiğinde buna PostgreSQL Row-Level Security
  eklenecek (savunma derinliği).

### 5. Token'ın tarayıcıda saklanması
- Token `sessionStorage`'da tutulur (sekme kapanınca silinir, kısa ömürlü: 5 dk, sessiz yenileme var).
- Bilinen risk: sayfada bir XSS açığı olursa token okunabilir. Daha güçlü seçenek **Backend for Frontend
  (BFF)**: token sunucuda kalır, tarayıcıya yalnızca `httpOnly` çerez gider. Bu projede kapsam dışı
  bırakıldı; üretime çıkarken değerlendirilecek.

## Sonuçlar
- ➕ Şifre, MFA, şifre sıfırlama gibi kritik işler olgun bir üründe (Keycloak).
- ➕ Yetki değişiklikleri anında ve admin ekranından yönetilebilir.
- ➕ Testlerde Keycloak gerekmez: testler kendi RSA anahtarıyla token imzalar, backend bu anahtara güvenir.
  İmza doğrulama dahil tüm zincir gerçekten çalışır.
- ➖ Kullanıcı iki sistemde yaşar (Keycloak + app_user); tutarlılık telafi işlemiyle sağlanır.
- ➖ Her istekte Redis'e bir çağrı yapılır (milisaniye altı). Redis çökerse ne olacağı 8. aşamada ele alınacak.
