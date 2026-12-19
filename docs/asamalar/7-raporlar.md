# Aşama 7: Raporlar

## Amaç
- Gereksinimdeki raporları vermek: açık iş emirleri (duruma göre), garanti onay oranı, FIFO stok değerlemesi, kritik stok,
  bayi bazında ciro, servis verimliliği.
- Her kullanıcının yalnızca görmeye yetkili olduğu veriyi görmesi (bayi kendini, distribütör kendisiyle ilgili kayıtları).
- Veri büyüdükçe rapor ekranının yavaşlamaması.
- [ADR-0015](../adr/0015-raporlama-okuma-modelleri.md)'yı uygulamak.

## Ne yapıldı
- **Yeni modül `reporting`:** yalnızca okur. Diğer modüllerin Java koduna bağımlı değil (yalnızca `identity.api`);
  tablolarını SQL ile okur.
- **Okuma modelleri (migration `V0700`):** üç materialized view, her biri ay × bayi × distribütör (ya da defter sahibi) düzeyinde:
  - `rpt_warranty_monthly`: sonuçlanan başvuru sayısı (tam / kısmi / red), talep ve onay tutarı, ortalama karar süresi.
  - `rpt_turnover_monthly`: kesilmiş satış faturaları eksi satış iadeleri (KDV hariç), cariye göre.
  - `rpt_service_monthly`: kapanan iş emri, ortalama teslim süresi, işçilik saati ve geliri, parça ve garanti tutarı.
  - Her birinde tekil indeks (`refresh ... concurrently` için) ve son yenileme zamanı (`report_refresh`).
- **Yenileme (`ReportRefreshScheduler`):** açılışta ve 5 dakikada bir. Veritabanı kilidiyle (`pg_try_advisory_xact_lock`)
  birden çok örnekte tek yenileme. Platform yöneticisi ekrandan "Şimdi yenile" diyebilir.
- **Anlık raporlar:** açık iş emirleri, stok değeri, kritik stok doğrudan kaynak tablodan.
- **REST `/api/v1/reports`** (`REPORTS:VIEW`): `work-orders`, `warranty?months=`, `stock`, `turnover?months=`, `service?months=`,
  `POST refresh` (yalnızca platform). Her uç tek istekte bir "pano" döner: özet sayılar + grafik serileri + tablolar.
- **Yetki (migration `V0106`):** servis danışmanı ve depo sorumlusu da raporları görür (her zaman kendi bayisi).
- **Ekran "Raporlar"** (recharts ile grafikler):
  - *Açık iş emirleri:* durum akışı sırasıyla yatay çubuklar (renk = o durumdaki ortalama yaş), bayilere göre dağılım,
    en eski 10 iş emri (bağlantılı).
  - *Garanti:* sonuçlanan başvuru, tutar bazlı onay oranı, adet bazlı red oranı, karar bekleyenler; aylık talep/onay
    çubukları + onay oranı çizgisi; bayilere göre onay oranı.
  - *Stok değeri:* FIFO değer (kalan lot × lot maliyeti), parça grubuna göre değer, depolar, kritik stok listesi ve doluluk.
  - *Ciro:* dönem cirosu, geçen ay ve önceki aya göre değişim, aylık alan grafiği, en çok satış yapılan cariler
    (platformda organizasyonlar).
  - *Servis verimliliği:* kapanan iş emri, ortalama teslim süresi, satılan işçilik saati, iş emri başına işçilik; aylık grafik; bayi tablosu.
  - Dönem seçimi (6 / 12 / 24 ay), "veriler ... itibarıyla" notu, sekme adreste (`?tab=`) tutulur.
- **Seed `V9700`:** 48 açık iş emri (yaşları 0-20 gün), "açık iş emirleri" raporu boş kalmasın diye.
- `ComingSoonPage` kaldırıldı: artık "yakında" sayfası kalmadı.

## Kararlar
- Ayrı, salt okunur rapor modülü; modül sınırı Java'da korunur, veritabanında rapor okuyabilir (ADR-0015).
- Geçmişe dönük raporlar materialized view'dan (en çok 5 dk eski), anlık olanlar kaynaktan.
- Oranlar uygulamada, toplamlar SQL'de; ortalamalar ağırlıklı birleştirilir.
- Ay sınırı Türkiye saatine göre.
- Elle yenileme yalnızca platform yöneticisi.
- Garanti onay oranı **tutar** üzerinden (kısmi onaylar doğru yansısın), red oranı **adet** üzerinden.

## Testler
- **Birim (`ReportServiceTest`, 6 test):** ay penceresi Türkiye saatine göre ve 1-36 aya sıkıştırılır; tutar/adet bazlı
  oranlar; boş veride sıfır (bölme hatası yok); ağırlıklı ortalama yaş; son iki tam ayın karşılaştırması; elle yenileme
  yalnızca platform.
- **Entegrasyon (`ReportingIT`, 5 test):**
  - Açık iş emri sayısı doğrudan SQL ile aynı; bayi yalnızca kendini, distribütör yalnızca kendi distribütörlüğündeki iş emirlerini görür.
  - Garanti: sonuçlanan sayı ve onay tutarı SQL ile aynı; distribütörün bayi listesi kendi başvurularındaki bayilerle sınırlı.
  - Ciro okuma modeli: fatura kesilince yenilemeden önce değişmez, yenilemeden sonra tam fatura tutarı kadar artar.
    Platform organizasyonlara göre görür.
  - Stok değeri FIFO lotlarının toplamı; distribütör yalnızca kendi ve bağlı bayilerinin depolarını görür; kritik liste kendi bayisi.
  - Teknisyen 403, depo sorumlusu 200; bayi elle yenileyemez (`report.platform-only`), platform yeniler.
- Toplam: 202 test (94 birim, 7 mimari, 101 entegrasyon), hepsi geçiyor.

## Nasıl denenir
1. `kadikoy.sahip` → Raporlar. Sekmeleri gezin; dönem seçimini değiştirin.
2. Bir taslak faturayı kesin; Ciro sekmesi değişmez (okuma modeli). En geç 5 dakika sonra (ya da `admin` ile "Şimdi yenile") yeni tutar görünür.
3. `anadolu.admin` (distribütör) ile aynı ekran: bayilere göre dağılım, yalnızca kendi markalarının iş emirleri ve stoğu.
4. Veritabanında: `select * from report_refresh;` son yenileme zamanları ve süreleri.

## Bilinen sınırlar
- **Teknisyen verimliliği bayi düzeyinde:** iş emrinde teknisyen ataması ve gerçek çalışma süresi (başla/bitir) tutulmuyor.
  Rapor, satılan standart işçilik saati ve teslim süresini bayi bazında verir. Teknisyen ataması eklendiğinde aynı görünüme
  bir kolon eklemek yeter.
- Materialized view her yenilemede baştan hesaplanır; çok büyük veride ay bazlı bölümleme ya da olay projeksiyonu gerekir.
- Rapor dışa aktarma (Excel/PDF) yok.
- Kritik stok, bayinin tüm depolarındaki kullanılabilir (eldeki − rezerve) adede bakar; depo bazında minimum yok.

## Öğrenilenler
- **Okuma ve yazma modeli ayrı olabilir (CQRS'in basit hali):** yazma tarafı normalleştirilmiş, okuma tarafı rapora göre önceden toplanmış.
- **Materialized view:** sorgunun sonucunu tablo gibi saklar; `refresh ... concurrently` okuyanları bekletmez ama tekil indeks ister.
- **Advisory lock:** veritabanını "dağıtık kilit" olarak kullanmak; birden çok örnekte tek iş çalışsın.
- **Tazelik bir özelliktir:** "en çok 5 dakika eski" kabul edilebilir bir ödünleşim, ama ekranda yazmalı.
- **Ortalamaların ortalaması yanlıştır:** aylık ortalamaları birleştirirken adetle ağırlıklandır.
- **Zaman dilimi:** "bu ay" sunucunun değil işin saat dilimine göre.
- **Rapor testi kaynağa karşı yazılır:** raporun kendi hesabını değil, aynı sorunun SQL cevabını karşılaştır.
- **Grafik seçimi:** sıralı durumlar için yatay çubuk (akış sırası korunur), zaman serisi için çubuk/alan, oran için ikinci eksende çizgi; boş aylar sıfırla doldurulur ki atlanmasın.
