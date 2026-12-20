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
- **NPM, sunucudaki diğer uygulamalarla ortak `proxy-network` ağından bağlanır.** Bu ağa yalnızca dışarı açılan dört servis
  katılır. Düz nginx kullanan sunucular için `127.0.0.1` portları ve ayrı bir ayar dosyası da duruyor.
- **Servis adları `pikero-` ile başlar.** Compose servis adını bağlı olduğu her ağda ad olarak yayınlar. Ortak ağda başka
  uygulamaların da `backend`, `redis`, `postgres` adları var; genel adlar trafiği yanlış uygulamaya götürebilirdi.
- **Sunucu paylaşılıyor:** her servisin bellek sınırı var, JVM'ler küçük yığın ve SerialGC ile çalışır (~1,8 GB → ~1,2 GB).
  Makinede bellek biterse işletim sistemi önce PikeRO'yu kapatır (`oom_score_adj`).
- **İmajlar geliştiricinin bilgisayarında derlenir** (`deploy/gonder.sh`), sunucuya hazır gider.
- **Token'ın `iss` alanı dış adres, imza anahtarları iç adres.** Backend anahtarları `keycloak:8080`'den alır; açılışı
  DNS'e, sertifikaya ya da nginx'e bağlı olmaz.
- **Servis şifreleri sunucuda üretilir** (`deploy/kur.sh` → `deploy/.env`, depoya girmez). Realm dosyası tektir; değişen
  değerler yer tutucudur (`${KEYCLOAK_CLIENT_SECRET:…}`), yerelde varsayılanlar geçerlidir.
- **Demo kullanıcıların şifresi herkese açıktır** ve giriş sayfasında yazar: amaç, deneyenin hemen girebilmesi. Bedeli,
  herkesin veriyi değiştirebilmesidir; veri sentetik olduğu için kabul edildi. Keycloak'ın hesap sayfası kapalıdır (kimse
  demo şifresini değiştiremez), fotoğraf deposunun boyutu sınırlıdır (paylaşılan disk dolmaz).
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
