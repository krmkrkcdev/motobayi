# ADR-0015: Raporlama: ayrı okuma modülü, materialized view ve anlık sorgu

- **Durum:** Kabul edildi
- **Tarih:** 2026-12-19

## Bağlam
- Gereksinimdeki raporlar birden çok modülün verisini birleştirir: açık iş emirleri (`service`), garanti onay oranı
  (`warranty`), FIFO stok değeri ve kritik stok (`inventory`), ciro (`accounting`), servis verimliliği (`service`).
- Ölçek hedefi: ~70 bayi, bayi başına günde ~20 iş emri. Yılda ~500 bin iş emri ve milyonlarca satır demek.
  Aylık toplamları her istekte ham tablodan hesaplamak, ekran açıldıkça veritabanına ağır yük bindirir.
- Modüller birbirinin Java koduna yalnızca `api` paketi üzerinden erişebilir ([ADR-0003](0003-hexagonal-ve-modul-sinirlari.md)).
  Raporlar için her modüle "rapor API'si" eklemek beş modülü değiştirmek ve veriyi Java'da birleştirmek demek.
- Bazı raporların **anlık** olması gerekir (açık iş emri, kritik stok: "şu an ne durumda?"), bazıları geçmişe dönüktür
  (aylık ciro, garanti onay oranı) ve birkaç dakika gecikmesi kimseyi etkilemez.

## Kararlar
- **Ayrı `reporting` modülü, yalnızca okur.** Kendi tablosu yalnızca okuma modelleridir; hiçbir modülün verisini
  değiştirmez. Diğer modüllerin Java koduna bağımlı değildir (yalnızca `identity.api`: oturumdaki kullanıcı). Kaynak
  tabloları **SQL düzeyinde** okur.
  - Bu, modül sınırının bilinçli bir istisnasıdır: sınır Java kodunda korunur (ArchUnit), veritabanında raporlama okuyabilir.
  - Bedeli: bir modül tablosunu değiştirirse rapor SQL'i de değişmeli. Entegrasyon testleri (rapor rakamını doğrudan
    SQL ile karşılaştırır) bunu yakalar.
- **İki tür sorgu:**
  - **Anlık** (açık iş emirleri, stok değeri, kritik stok): doğrudan kaynak tablodan, mevcut indekslerle. Açık iş emri
    sayısı küçüktür; stok sorgusu kalan lot (`remaining > 0`) ile sınırlıdır.
  - **Okuma modeli** (garanti, ciro, servis verimliliği): PostgreSQL **materialized view**. Ay × bayi × distribütör
    düzeyinde önceden toplanmış satırlar. Ekran sorgusu yüzlerce satırı toplar, milyonlarcasını değil.
- **Yenileme:** `ReportRefreshScheduler` 5 dakikada bir (`motobayi.reporting.refresh-interval`) ve uygulama açılışında
  `refresh materialized view concurrently` çalıştırır.
  - `concurrently`: yenileme sürerken okuyanlar beklemez, eski veriyi görür (her görünümde tekil indeks gerekir).
  - `pg_try_advisory_xact_lock`: birden çok uygulama örneği varsa yalnızca biri yeniler; diğeri beklemeden çıkar.
  - `report_refresh` tablosu son yenileme zamanını tutar; ekranda "veriler 05:35 itibarıyla" yazar.
  - Elle yenileme yalnızca platform yöneticisine açık (herkese açık olsaydı ekranı yenileyen her kullanıcı ağır bir
    işlem başlatabilirdi).
- **Kiracı kapsamı sorgunun içinde:** bayi `dealer_id = :org`, distribütör `distributor_id = :org` (kayıttaki
  distribütör; bayinin başka distribütörlerle olan işini görmez), platform hepsi. Stokta distribütör kendi deposunu ve
  bağlı bayilerin depolarındaki **kendi markasının** parçalarını görür. Ciro her zaman defter sahibinin kendi defteri;
  platform organizasyonlara göre görür. Kapsam istekten değil oturumdan gelir.
- **Oranlar Java'da, toplamlar SQL'de.** Ağırlıklı ortalamalar (ör. aylık ortalama karar süresi) SQL'de
  `sum(ortalama × adet) / sum(adet)` ile birleştirilir; ortalamaların ortalaması alınmaz.
- **Ay sınırı Türkiye saatine göre** (`Europe/Istanbul`): 31 Aralık 23:30'da kesilen fatura Aralık'ta görünür.

## Değerlendirilen alternatifler
- **Her istekte ham tablodan toplamak:** en basiti, veri küçükken yeterli. Ölçek hedefinde ekran başına saniyeler
  süren sorgu ve veritabanı yükü. Reddedildi (anlık raporlar hariç).
- **Olaylardan beslenen kendi rapor tabloları (CQRS projeksiyonu):** Kafka olaylarıyla artımlı güncellenen tablolar.
  Her olay türü için projeksiyon kodu, yeniden oynatma ve tutarlılık sorunları. Materialized view aynı sonucu SQL'le,
  çok daha az kodla verir. Gecikme ihtiyacı (dakikalar) buna izin veriyor. Olay sayısı ve gecikme gereksinimi büyürse
  bir sonraki adım bu.
- **Ayrı analitik veritabanı (ClickHouse, BigQuery):** bu ölçekte gereksiz operasyon yükü.
- **Rapor kütüphanesi / BI aracı (Metabase vb.):** hızlı ama kiracı kapsamını (hangi bayi neyi görür) uygulamanın
  dışında ikinci kez tanımlamak gerekir.

## Sonuçlar
- ➕ Rapor ekranı, veri büyüse de önceden toplanmış birkaç yüz satırı okur.
- ➕ İş modülleri raporlardan habersiz; yeni rapor için yalnızca `reporting` değişir.
- ➕ Yenileme sırasında okuma kesilmez.
- ➖ Okuma modeli raporları en çok 5 dakika eskidir; ekranda açıkça yazılır.
- ➖ Rapor SQL'i diğer modüllerin tablo yapısına bağlıdır (Java'da değil, veritabanında bağımlılık).
- ➖ Materialized view her yenilemede baştan hesaplanır (artımlı değil). Ölçek büyürse ay bazlı bölümleme ya da
  projeksiyon tablolarına geçilir.
