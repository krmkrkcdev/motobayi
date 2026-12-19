# Aşama 6b: Dış muhasebe programına aktarım (Resilience4j)

## Amaç
- Kesilen her faturayı, organizasyonun kullandığı dış muhasebe programına güvenilir şekilde aktarmak.
- Dış sistem yavaş, hatalı ya da kapalıyken uygulamanın etkilenmemesini sağlamak: zaman aşımı, yeniden deneme, devre kesici.
- Aynı faturanın iki kez aktarılmasını önlemek ve başarısız aktarımları görünür kılmak.
- [ADR-0006](../adr/0006-muhasebe-entegrasyonu.md)'yı uygulamak.

## Ne yapıldı
- **Port `AccountingExportPort`:** "faturayı aktar, dış kayıt numarasını döndür". Gerçek bir program için yeni adapter yazmak yeter.
- **Simülatör (`SimulatedAccountingSystem`):** değişken gecikme, belirli oranda "503", belirli oranda yanıt vermeme (5 sn). Aynı faturaya aynı dış numarayı döner (dış tarafta idempotency). Ayarları çalışırken değiştirilebilir.
- **Dayanıklılık katmanı (`ResilientAccountingExport`):** `Retry → CircuitBreaker → TimeLimiter → simülatör`. Dış çağrı sanal thread'de; süre sınırı 3 sn; 3 deneme artan beklemeyle; son çağrıların %50'si hatalıysa devre 30 sn açılır.
- **Dinleyici (`ExportListener`):** `motobayi.accounting.invoice-issued` olayını kendi tüketici grubuyla (`accounting.export`) dinler. Transaction açmaz.
- **Durum tablosu `accounting_export`** (migration `V0601`): fatura başına tek satır; durum (sürüyor / aktarıldı / başarısız), deneme sayısı, son hata, dış kayıt numarası, yeniden deneme için olayın kendisi (`jsonb`).
- **Yeni ekran yetkisi `ACCOUNTING_EXPORTS`** (migration `V0105`): platform, distribütör yöneticisi, bayi sahibi ve muhasebe rollerine.
- **REST `/api/v1/accounting/exports`:**
  - `GET` (durum, metin; sayfalı), `GET /{invoiceId}`, `GET /status` (sayılar, devre durumu, kurallar; platforma simülatör ayarları).
  - `POST /{invoiceId}/retry` (yalnızca kendi defterindeki, başarısız aktarım).
  - `PUT /simulator`, `POST /circuit/reset` (yalnızca platform).
- **Ekran "Muhasebe Aktarımı":**
  - Aktarıldı / başarısız / sürüyor sayıları; devre kesicinin durumu (kapalı / açık / yarı açık), hata oranı ve eşik; kurallar. 2 saniyede bir yenilenir.
  - Aktarım listesi: dış kayıt numarası ya da hata nedeni, deneme sayısı, "Yeniden dene".
  - Platform için simülatör paneli: hata oranı, yanıt vermeme oranı, gecikme aralığı kaydırıcıları ve "Devreyi kapat".
  - Fatura detayında aktarım etiketi ("Muhasebe: Aktarıldı · EXT-0000012").
- **Seed `V9601`:** seed faturalarının aktarım geçmişi; en yeni 40 faturanın bir kısmı "başarısız" (ekranda yeniden deneme gösterilebilsin).
- **Düzeltmeler:**
  - Muhasebe servislerindeki "bulunamadı" hataları projenin kuralına uyar (`invoice.not-found`, `account.not-found`...). 6a'da Türkçe ad verilmişti; boşluk ya da "ö" içeren adlar hata adresini bozup 404 yerine 500 üretiyordu.
  - Uygulama açılırken Redis'teki yetki önbelleği temizlenir. Yeni sürümün migration'ı bir rol yetkisi eklediğinde kullanıcılar 10 dakika boyunca eski yetkiyle kalıyordu (bu aşamadaki yeni ekran bunu ortaya çıkardı).

## Kararlar
Ayrıntılar [ADR-0006](../adr/0006-muhasebe-entegrasyonu.md)'nın "Uygulamada netleşenler" bölümünde:
- Dış sistem hatası mesajın hatası değildir: sonuç tabloya "başarısız" yazılır, istisna Kafka'ya fırlatılmaz (iki katmanın yeniden denemesi çarpışmasın). DLT bozuk mesajlar için kalır.
- Aktarım transaction dışında; durum tablosu kısa adımlarla yazılır.
- İdempotency anahtarı fatura kimliği; iki tarafta da uygulanır.
- Devre açıkken yeniden deneme yapılmaz.
- Simülatörü yalnızca platform ayarlar; diğerleri devre durumunu ve kuralları görür.

## Testler
- **Entegrasyon (`AccountingExportIT`, 6 test, gerçek Kafka ile; testte süre sınırı 300 ms, devre bekleme 2 sn):**
  - Kesilen fatura aktarılır (`EXT-nnnnnnn`, 1 deneme). Aynı olay yeniden gelince dış sistem çağrılmaz. Liste ve kiracı süzmesi; başka bayi 403; aktarılmışı yeniden denemek 422.
  - Dış sistem hep hata verir → tam 3 dış çağrı, "başarısız", hata nedeni. Başka bayi ve teknisyen yeniden deneyemez; sistem düzelince yeniden deneme → "aktarıldı", 2 deneme.
  - Dış sistem yanıt vermez → zaman aşımı, "başarısız".
  - İki fatura × 3 başarısız deneme → devre açılır; üçüncü fatura dış sistem hiç çağrılmadan "Devre açık" nedeniyle başarısız. Bekleme sonrası yarı açık; sağlıklı sistemle devre kapanır.
  - Simülatörü yalnızca platform ayarlar (bayi 403, diğerleri ayarları görmez); geçersiz aralık 422, oran 1'den büyük 400.
  - Olmayan kayıtlar 404 ve kararlı hata kodlarıyla.
- Toplam: 191 test (88 birim, 7 mimari, 96 entegrasyon), hepsi geçiyor.

## Nasıl denenir
1. Backend'i yeniden başlatın. `kadikoy.sahip` → Muhasebe → Muhasebe Aktarımı: sayılar, devre "Kapalı", aktarım listesi. "Başarısız" filtresinden birini "Yeniden dene".
2. Faturalar'dan bir taslağı kesin, fatura detayında birkaç saniye içinde "Muhasebe: Aktarıldı · EXT-..." etiketi.
3. Platform yöneticisi (`admin`) ile aynı ekran: simülatör panelinde hata oranını %100 yapıp "Uygula". Kadıköy ile birkaç fatura kesin: devre "Açık" olur, "dış sisteme ulaşan istek" sayısı artmayı bırakır, yeni aktarımlar "Devre açık" nedeniyle başarısız. Hata oranını %0 yapın; 30 sn sonra devre yarı açık, sonra kapalı. Başarısızları yeniden deneyin.
4. Yanıt vermeme oranını yükseltin: aktarımlar 3 sn'de zaman aşımına düşer.
5. Metrikler: `/actuator/metrics/resilience4j.circuitbreaker.state` ve `resilience4j.retry.calls`.

## Bilinen sınırlar
- Başarısız aktarımlar kendiliğinden yeniden denenmez; kullanıcı dener (zamanlanmış bir süpürücü sonraki iş).
- Devre kesici uygulama örneği başınadır; birden çok örnekte her biri kendi devresini tutar.
- Simülatör ayarları bellekte; uygulama yeniden başlayınca `application.yml`'deki değerlere döner.
- Organizasyon başına farklı muhasebe programı seçimi yok; tek adapter herkes için.
- Gerçek bir programın hesap planı eşlemesi (hesap kodları) yok; bilerek kapsam dışı.

## Öğrenilenler
- **Zaman aşımı, yeniden deneme, devre kesici birlikte:** her biri tek başına eksik. Zaman aşımı olmadan yeniden deneme sonsuz bekler; devre kesici olmadan yeniden deneme çökmüş sisteme yük bindirir; yeniden deneme olmadan anlık bir hata kalıcı olur.
- **Katman sırası anlamı değiştirir:** Retry dışta olunca her deneme devreye sayılır; devre açılınca kalan denemeler hemen biter.
- **Hangi hata yeniden denenir:** geçici hata (503, zaman aşımı) evet; devre açık hayır (anlamsız).
- **Yeniden denemeler çarpışmasın:** aynı işi iki katman (Kafka + Resilience4j) tekrar ederse deneme sayısı çarpılır. Sorumluluğu tek katmana ver.
- **Dış çağrıda transaction açma:** bağlantı havuzu yavaş bir dış sistem yüzünden tükenebilir.
- **İdempotency anahtarı:** "en az bir kez" teslimin bedeli; hem bizde hem dış sistemde aynı anahtar.
- **Sanal thread ve `CompletableFuture`:** bekleyen iş için ucuz thread; `TimeLimiter` beklemeyi keser.
- **Önbellek ve sürüm geçişi:** veriyle gelen yetki değişikliği (migration) önbelleği bilmez; açılışta temizlemek basit ve güvenli.
- **Hata kodları API sözleşmesidir:** insan okuyacağı ad değil, makinenin okuyacağı sabit anahtar.
