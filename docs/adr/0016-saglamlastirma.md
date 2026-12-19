# ADR-0016: Sağlamlaştırma: istek sınırı, güvenlik başlıkları, veri saklama, kaynak sınırları

- **Durum:** Kabul edildi
- **Tarih:** 2026-12-19

## Bağlam
- Uygulama çok kiracılı: bir kullanıcının (ya da hatalı bir betiğin) aşırı isteği diğer bayileri yavaşlatmamalı.
- API tarayıcıdan çağrılıyor; yanıtların başka bir sitede çerçeveye alınması, içerik türünün tahmin edilmesi gibi tarayıcı
  saldırılarına karşı varsayılanlar sıkılaştırılmalı.
- Outbox ve "işlenmiş olay" tabloları her olayla büyüyor; temizlenmezse sınırsız büyür ve sorgular yavaşlar.
- Sanal thread'lerle ([ADR-0007](0007-java21-spring-boot-4.md)) aynı anda binlerce istek bekleyebilir. Thread artık sınır
  değil; sınır başka yerde konmalı.
- Arama "içinde geçen" (`like '%...%'`) yapılıyor; B-tree indeks bunu hızlandıramaz.

## Kararlar
- **Kullanıcı başına istek sınırı** (Resilience4j `RateLimiter`, `ApiRateLimitFilter`): saniyede 100 istek (ayarlanabilir).
  Aşan istek beklemeden `429 Too Many Requests` + `Retry-After` + Problem Details (`rate-limit.exceeded`) alır.
  - Anahtar JWT'deki kullanıcı (IP değil): aynı ofisteki herkes tek kişi sayılmasın.
  - Kimlik doğrulamasından sonra çalışır; kimliksiz istek zaten 401.
  - Sınır uygulama örneği başınadır. Birden çok örnekte ortak sınır gerekirse API ağ geçidi ya da Redis sayacı.
- **Güvenlik başlıkları** (Spring Security): `Content-Security-Policy` (aynı kaynak, çerçeveleme/eklenti yok),
  `X-Frame-Options: DENY`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: no-referrer`, `Permissions-Policy`
  (kamera/mikrofon/konum kapalı), `Cross-Origin-Opener-Policy`. HTTPS'te HSTS Spring Security varsayılanıyla eklenir.
- **Veri saklama** (`MessagingRetention`, saatte bir): yayınlanmış outbox olayları 7 gün, işlenmiş olay kayıtları 30 gün
  sonra, 1000'lik parçalarla silinir. İşlenmiş olay süresi, Kafka'nın saklama süresinden (7 gün) uzun olmak zorunda
  (aksi halde yeniden teslim edilen eski bir olay ikinci kez işlenebilir). Uygulama Kafka'nın ayarını okumaz; açılışta
  yalnızca bu sürenin outbox saklama süresinden uzun olduğunu doğrular. Kafka'nın saklama süresi uzatılırsa
  `processed-retention` da elle uzatılmalı.
- **Kaynak sınırları:** bağlantı havuzu 20 (`DB_POOL_SIZE`), bağlantı bekleme en çok 5 sn; JSON yanıtları 2 KB üstünde
  gzip ile sıkıştırılır; kapanışta süren istekler bitirilir (graceful shutdown).
- **Arama indeksleri:** iş emri numarası, şasi, plaka, müşteri adı, fatura numarası ve cari adı için `pg_trgm` GIN
  indeksleri. Açık iş emirleri için kısmi indeks (yalnızca kapanmamış satırlar).
- **Frontend paket bölme:** her sayfa ayrı paket (`React.lazy`), büyük kütüphaneler (React, antd, grafik) ayrı ve uzun
  süre önbellekte kalan dosyalarda.

## Değerlendirilen alternatifler
- **IP başına sınır:** NAT arkasındaki bir bayinin tüm çalışanları tek IP'den gelir; haksız sınırlama. Reddedildi.
- **Kendi sayaç kodumuz:** basit ama zaman dilimi, eşzamanlılık ve test edilebilirlik Resilience4j'de hazır.
  Zaten kullandığımız kütüphanenin çekirdek modülü yeterli.
- **Outbox satırını yayınlayınca hemen silmek:** en sade, ama "bu olay ne zaman, hangi içerikle gönderildi" sorusu için
  birkaç günlük iz değerli (hata ayıklama, yeniden oynatma). 7 gün saklanıyor.
- **Tablo bölümleme (partitioning) ile saklama:** çok büyük hacimde en ucuz silme yöntemi (eski bölümü düşür). Bu ölçekte
  parça parça DELETE yeterli.

## Sonuçlar
- ➕ Tek kullanıcının yükü diğer kiracıları etkilemez; ölçümde 1 saniyedeki 1000 istekten 100'ü geçti, 900'ü 429 aldı.
- ➕ Mesajlaşma tabloları sabit boyutta kalır.
- ➕ Arama 200 bin iş emrinde 88 ms'den 0,3 ms'ye indi; açık iş emri sorgusu 15,5 ms'den 1,4 ms'ye ([aşama 8 belgesi](../asamalar/8-performans-ve-saglamlastirma.md)).
- ➖ İstek sınırı örnek başına; ölçeklenince ortak sayaç gerekir.
- ➖ Trigram indeksleri yazmayı biraz yavaşlatır ve yer kaplar (okuma ağırlıklı ekranlar için kabul edilebilir).
