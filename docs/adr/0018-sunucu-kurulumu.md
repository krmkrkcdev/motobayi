# ADR-0018: Sunucu kurulumu: tek alan adı, tek makine, Docker Compose

**Durum:** Kabul edildi

## Bağlam
- Proje `pikero.devposs.com` adresinde gösterim için yayınlanacak. Yereldeki `compose.yaml` buna uygun değil: şifreler
  depoda yazılı, portlar herkese açık, Keycloak geliştirme kipinde, uygulama ise IDE'den çalışıyor.
- Sunucuda zaten Nginx Proxy Manager (NPM) var; alan adları ve sertifikalar orada yönetiliyor. NPM de bir konteynerdir.

## Karar
- **Ayrı bir `deploy/compose.yaml`**, ayrı proje adıyla (`pikero`). Yerel kurulumla veri ya da port paylaşmaz.
- **Tek alan adı.** Arayüz `/`, API `/api/`, giriş `/auth/`, fotoğraflar `/pikero-photos/`. Tarayıcı için her şey aynı
  kaynaktır: CORS gerekmez, tek sertifika ve tek DNS kaydı yeter.
- **TLS nginx'te biter.** Konteynerler yalnızca `127.0.0.1`'i dinler; PostgreSQL, Kafka ve Redis'in portu hiç açılmaz.
- **NPM, `pikero-proxy` adlı ayrı bir ağdan bağlanır.** Bu ağda yalnızca dışarı açılan dört servis vardır. Düz nginx kullanan
  sunucular için `127.0.0.1` portları ve ayrı bir ayar dosyası da duruyor.
- **Token'ın `iss` alanı dış adres, imza anahtarları iç adres.** Backend anahtarları `keycloak:8080`'den alır; açılışı
  DNS'e, sertifikaya ya da nginx'e bağlı olmaz.
- **Şifreler sunucuda üretilir** (`deploy/kur.sh` → `deploy/.env`, depoya girmez). Realm dosyası tektir; değişen değerler
  yer tutucudur (`${PIKERO_DEMO_PASSWORD:Test1234!}`), yerelde varsayılanlar geçerlidir.
- **Dışarıya kapalı olanlar:** Keycloak yönetim paneli ve `master` realm'i, `/actuator`, Swagger, şifreyle doğrudan token
  alma (password grant). Üst üste hatalı girişte hesap geçici kilitlenir.
- **Sentetik veriyle açılır.** Boş bir sistemde gösterilecek bir şey yoktur; gerçek kullanımda seed satırları kaldırılır.

## Değerlendirilen seçenekler
- **Keycloak için ayrı alt alan adı (`auth.…`):** yaygın bir düzendir, ama ikinci DNS kaydı ve sertifika ister; tek uygulama
  için kazancı yok.
- **Kubernetes:** tek makinelik bir gösterim için fazla.
- **İmajları CI'da derleyip GitHub'dan çekmek:** sunucuyu derleme yükünden kurtarır. Depo gizli olduğu için sunucuda ek
  kayıt defteri girişi gerekir; ileride eklenebilir.

## Sonuçlar
- Tek makine kapanırsa sistem kapanır; güncellemede kısa bir kesinti olur.
- Yedek alma otomatik değildir (`deploy/README.md`'de komutu var).
