# Aşama 8: Performans ve sağlamlaştırma

## Amaç
- Veri büyüdükçe yavaşlayacak noktaları ölçmek ve düzeltmek.
- Çok kiracılı uygulamada bir kullanıcının yükünün diğerlerini etkilememesi.
- Tarayıcı tarafı saldırılara karşı güvenli varsayılanlar.
- Sınırsız büyüyen tabloları sınırlamak.
- İlk açılışta indirilen frontend kodunu küçültmek.
- [ADR-0016](../adr/0016-saglamlastirma.md)'yı uygulamak.

## Ne yapıldı
- **Kullanıcı başına istek sınırı** (`ApiRateLimitFilter`, Resilience4j RateLimiter): saniyede 100 istek; fazlası 429 +
  `Retry-After` + Problem Details. Ayar: `motobayi.security.rate-limit.*`.
- **Güvenlik başlıkları:** CSP, `X-Frame-Options: DENY`, `nosniff`, `Referrer-Policy: no-referrer`, `Permissions-Policy`,
  `Cross-Origin-Opener-Policy`. Hata yanıtlarında da var.
- **Mesajlaşma tablolarının temizliği** (`MessagingRetention`, migration `V0003`): yayınlanmış outbox olayları 7 gün,
  işlenmiş olay kayıtları 30 gün sonra, parça parça silinir. Yayınlanmamış olaya dokunulmaz.
- **Arama ve açık iş emri indeksleri** (migration `V0402`, `V0602`): `pg_trgm` GIN indeksleri (iş emri no, şasi, plaka,
  müşteri adı, fatura no, cari adı) ve açık iş emirleri için kısmi indeks.
- **Kaynak sınırları:** bağlantı havuzu 20 ve 5 sn bekleme; JSON yanıtlarında gzip; graceful shutdown.
- **Frontend paket bölme:** sayfalar `React.lazy` ile ayrı paketlerde; React, antd ve grafik kütüphanesi ayrı dosyalarda.
- **Derleme düzeltmesi:** `./mvnw install -DskipTests` entegrasyon testlerini de çalıştırıyordu (failsafe bu bayrağı
  kendiliğinden dinlemiyordu). Artık 8 saniye; `verify` her şeyi çalıştırmaya devam ediyor.
- **antd 6 uyarıları:** kullanım dışı `valueStyle` ve `Spin tip` yeni karşılıklarıyla değiştirildi.
- **Ölçüm araçları** (`perf/`): `indeks-olcumu.sql` (geri alınan transaction'da 200 bin satırla indeks karşılaştırması),
  `yuk-testi.sh` (ApacheBench ile uç nokta başına istek/sn ve gecikme yüzdelikleri).

## Ölçümler

### İndeksler (200 bin sentetik iş emri, `perf/indeks-olcumu.sql`)
| Sorgu | İndekssiz | İndeksli | Plan |
|---|---|---|---|
| Numarada "içinde geçen" arama (`like '%0123456%'`) | 87,9 ms | 0,3 ms | paralel tam tarama → trigram bitmap |
| Bir bayinin açık iş emirleri (duruma göre) | 15,5 ms | 1,4 ms | bayinin 54 bin satırı → yalnızca 1002 açık satır |

Kısmi indeks 48 KB; bayinin tüm iş emirlerini tutan indeks 1,8 MB. Kapalı iş emirleri çoğaldıkça fark büyür.

### Yük testi (`perf/yuk-testi.sh`, 1000 istek, 20 eşzamanlı, dizüstü bilgisayar, tüm altyapı aynı makinede, izleme %100 örnekleme)
| Uç nokta | istek/sn | p50 (ms) | p95 (ms) | p99 (ms) | hata |
|---|---|---|---|---|---|
| Oturum (`/me`, Redis önbellek) | 866 | 14 | 36 | 54 | 0 |
| İş emri listesi | 1068 | 16 | 33 | 50 | 0 |
| İş emri araması (trigram) | 1275 | 15 | 23 | 28 | 0 |
| Fatura listesi | 1174 | 14 | 33 | 52 | 0 |
| Rapor: açık iş emirleri | 1366 | 11 | 35 | 54 | 0 |
| Rapor: ciro (okuma modeli) | 1650 | 11 | 21 | 28 | 0 |
| Rapor: stok değeri (FIFO) | 1320 | 13 | 25 | 42 | 0 |

Hedef ölçek (~70 bayi × günde 20 iş emri) saniyede birkaç istek demek; bu, rahat bir pay bırakıyor. Ölçüm istek sınırı
yükseltilerek yapıldı (aşağıda).

### İstek sınırı
Varsayılan ayarla aynı kullanıcı 0,9 saniyede 1000 istek gönderdi: 100'ü geçti, 900'ü `429` ve `Retry-After: 1` aldı.

### Frontend ilk yükleme (`npm run build`)
| | Önce | Sonra |
|---|---|---|
| İlk açılışta inen JavaScript | 2.231 KB (gzip 674 KB), tek dosya | ~1.610 KB (gzip ~508 KB), 4 dosya |
| Grafik kütüphanesi | ilk açılışta | yalnızca Raporlar açılınca (gzip 129 KB) |
| Uygulama kodu değişince yeniden inen | 2.231 KB | yalnızca uygulama paketi (~94 KB) ve değişen sayfa |

## Kararlar
- Sınır kullanıcı başına, uygulama örneği başına (ADR-0016).
- Outbox 7 gün, işlenmiş olay 30 gün; ikincisi Kafka saklama süresinden uzun olmak zorunda.
- "İçinde geçen" arama için trigram; açık kayıtlar için kısmi indeks.
- Büyük kütüphaneler ayrı önbelleklenen dosyalarda; sayfalar ilk ziyarette yüklenir.

## Testler
- **Birim (`ApiRateLimitFilterTest`, 2 test):** her kullanıcının ayrı sınırı; aşınca 429, `Retry-After`, Problem Details;
  API dışı ve kimliksiz istekler sayılmaz.
- **Entegrasyon:**
  - `SecurityHardeningIT` (3 test): başlıklar başarılı ve hata yanıtlarında; büyük JSON gzip ile en az 3 kat küçülür
    (düz JDK HttpClient ile gerçek port).
  - `MessagingRetentionIT` (1 test): eski yayınlanmış olay ve eski işlenmiş olay kaydı silinir; yeni olanlar ve
    yayınlanmamış olay kalır.
- Toplam: 208 test (96 birim, 7 mimari, 105 entegrasyon), hepsi geçiyor.

## Nasıl denenir
1. `docker exec -i motobayi-postgres-1 psql -U motobayi -d motobayi < perf/indeks-olcumu.sql`: planları ve süreleri gösterir; veritabanını değiştirmez.
2. Backend'i istek sınırı yükseltilmiş başlatıp `perf/yuk-testi.sh` (komut betiğin başında).
3. Normal başlatıp aynı kullanıcıyla hızlı istek: `ab -n 1000 -c 20 -H "Authorization: Bearer <token>" http://localhost:18080/api/v1/me` → "Non-2xx responses: 900".
4. `curl -i` ile herhangi bir API yanıtında güvenlik başlıkları.
5. Tarayıcının ağ sekmesinde: ilk açılışta `react`, `antd`, `index` dosyaları; Raporlar'a girince `charts` ve sayfa paketi.

## Bilinen sınırlar
- İstek sınırı örnek başına; birden çok örnekte ortak sınır yok.
- Yük testi tek makinede; gerçek ağ gecikmesi ve ayrı veritabanı sunucusu yok. Amaç karşılaştırma ve darboğaz bulmak.
- antd tek başına ~1,2 MB; daha küçültmek için ağaç sallama dostu içe aktarma ya da daha hafif bileşenler gerekir.
- `/actuator/prometheus` herkese açık; üretimde yalnızca iç ağdan erişilmeli (ters vekil ya da ayrı yönetim portu).

## Öğrenilenler
- **Önce ölç:** EXPLAIN ANALYZE ve yük testi olmadan "indeks ekleyelim" tahmindir. Ölçüm, geri alınan bir transaction'da
  veritabanını kirletmeden yapılabilir.
- **B-tree "baştan eşleşme", trigram "içinde geçen" arama içindir.**
- **Kısmi indeks:** azınlıktaki satırları (açık kayıtlar) sorguluyorsan yalnızca onları indeksle.
- **Sanal thread'le sınır taşınır:** thread havuzu artık darboğaz değil; bağlantı havuzu ve istek sınırı korur.
- **Rate limiting'in anahtarı önemli:** IP değil kullanıcı.
- **Saklama süreleri birbirine bağlı:** idempotency kaydı, mesajın yeniden gelebileceği süreden uzun yaşamalı.
- **Büyük silme parça parça yapılır.**
- **Güvenlik başlıkları ucuz ama etkili savunma katmanıdır.**
- **Kod bölme ve önbellek:** sık değişen uygulama kodunu seyrek değişen kütüphanelerden ayırmak, her sürümde indirilen miktarı azaltır.
- **Derleme aracını da test et:** `-DskipTests`'in gerçekten atladığını varsayma.
