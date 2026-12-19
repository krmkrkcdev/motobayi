# Aşama 6a: Muhasebe: cari, fatura, ayna fatura, tahsilat

## Amaç
- İş emri, garanti kararı ve stok transferinden doğan parayı kayda geçirmek.
- Bayi ile distribütörün birbirine kestiği faturaları iki tarafın defterinde tutarlı tutmak.
- Tahsilat ve ödemeleri faturalara bağlayıp cari bakiyelerini göstermek.

## Ne yapıldı
- **Yeni modül `modules/accounting`** (hexagonal, JdbcClient):
  - **Cari (`account`):** müşteri, bayi, distribütör, tedarikçi. Platformdaki bayi/distribütör ve iş emri müşterisi carileri kendiliğinden açılır ve kaynağına bağlıdır; dört tür de elle açılabilir (bayi/distribütörde önce platformdaki kayıt seçilir).
  - **Fatura (`invoice`, `invoice_line`):** satış, alış, satış iadesi, alış iadesi. Taslak → kesildi. Toplamlar satır bazında kuruşa yuvarlanır.
  - **Ayna fatura:** organizasyonlar arası satış kesilince karşı tarafın defterine aynı transaction'da alış olarak işlenir.
  - **İade:** satır ve miktar seçilerek, hemen kesilir; aynalıysa karşı tarafta da işlenir.
  - **Tahsilat/ödeme (`payment`, `payment_allocation`):** faturalara dağıtılır; kalan avans olur.
  - **Defter (`ledger_entry`):** kesilen her fatura ve kaydedilen her tahsilat/ödeme bir satır; bakiye ve ekstre buradan.
  - Migration `V0600`.
- **Olaylardan taslak** (`InvoiceDraftListeners`, her biri ayrı tüketici grubu):
  - `motobayi.service.work-order-completed` → müşteri ödeyenli satırlardan müşteriye satış taslağı (vade 0).
  - `motobayi.warranty.claim-decided` → onaylanan satırlardan bayiden distribütöre satış taslağı (vade 30 gün). Kısmi onaylı satırda ad "(kısmi onay)" ile biter.
  - **Yeni olay** `motobayi.inventory.transfer-received` (inventory outbox'ı) → organizasyonlar arası transfer teslim alınınca gönderenin defterinde satış taslağı.
- **Fatura kesildi olayı** `motobayi.accounting.invoice-issued` (6b'deki dış aktarım bunu dinleyecek).
- **Diğer modüllerde küçük değişiklikler:**
  - `identity.api.OrganizationRef` artık vergi numarasını taşır.
  - `service.api.CustomerDirectory`: müşteri adı ve iletişim bilgisi için okuma arayüzü.
  - `inventory`: `TransferEventPublisher` portu ve outbox adaptörü.
- **REST:**
  - `/api/v1/accounting/accounts`: liste (tür, metin, yalnızca bakiyesi olanlar), detay + ekstre, oluştur, düzenle; `GET /organizations` ve `POST /organizations/{id}` ile kayıtlı bayi/distribütöre cari.
  - `/api/v1/accounting/invoices`: liste (tür, durum, ödeme durumu, cari, kaynak belge, metin, vadesi geçmiş), detay, taslak oluştur/düzenle/sil, `POST /{id}/issue`, `POST /{id}/returns`.
  - `/api/v1/accounting/payments`: liste, detay, `GET /open-invoices?accountId&direction`, kaydet.
- **Ekranlar:**
  - **Cari Hesaplar:** borç, alacak, bakiye (B/A), vadesi geçmiş tutar. Cari kartında yürüyen bakiyeli ekstre.
  - **Faturalar:** Tümü / Satış / Alış / İadeler; durum, ödeme durumu, vadesi geçmiş filtreleri. Ayna fatura işaretli.
  - **Fatura detayı:** taslakta düzenle / sil / kes; kesilmişte tahsil et (ya da öde) ve iade. Tahsilatlar ve iadeler listesi, kaynak belgeye ve karşı tarafın numarasına bağlantı.
  - **Yeni fatura:** satır ekleyerek, canlı ara toplam / KDV / genel toplam.
  - **Tahsilat ve Ödemeler:** liste, ayrıntı çekmecesi, yeni kayıt. Açık faturalara elle ya da "eski vadeden başlayarak" otomatik dağıtım; fazla dağıtım engellenir.
  - İş emri ve garanti başvurusu detayında faturanın bağlantısı ("taslak hazırlanıyor…" → `SF-...`).
- **Seed `V9600`:** geçmiş iş emirleri ve garanti kararlarından tamamen SQL ile türetilir. 126 cari, 272 kesilmiş satış + 90 ayna alış + 18 taslak fatura, 237 tahsilat ve 71 ödeme. Seed numaraları `9xxxxx` aralığında; çalışırken verilen numaralar `000001`'den başlar ve çakışmaz.

## Kararlar
Ayrıntılar [ADR-0014](../adr/0014-muhasebe-modeli.md)'de:
- Olaylar taslak üretir, kullanıcı keser (kullanıcı kararı).
- Organizasyonlar arası faturanın aynası karşı tarafa kendiliğinden işlenir (kullanıcı kararı).
- Tahsilat/ödeme faturaya bağlı kapanır; kalan avanstır (kullanıcı kararı).
- Numara ve tarih kesimde verilir; kesilen fatura değişmez, düzeltme iade ile.
- Bakiye saklanmaz, defterden hesaplanır. Ödemeler aynalanmaz.
- Platform yöneticisi görür, yazamaz.

## Testler
- **Birim (`InvoiceTest` 10, `PaymentAndAccountTest` 3):** satır bazında yuvarlama (1.299,99 + 260,00 KDV = 1.559,99), doğrulamalar, kesimden sonra değişmezlik, olaydan gelen taslağın kilidi, dağıtım ve fazla dağıtım, vade ve vadesi geçmiş, kısmi iade ve sınırı, ayna faturanın oluşumu, iade türleri, defterin yönü, ödeme kayıt kuralları, cari doğrulamaları.
- **Entegrasyon (`AccountingIT`, 7 test, gerçek Kafka ile):**
  - Müşteri + garanti satırlı iş emri → yalnızca müşteri satırlarıyla taslak; satır değiştirme ve silme 422; kes (`SF-yyyy-nnnnnn`); ikinci kesim 422; fazla tahsilat 422; tam tahsilat → ödendi, cari bakiyesi 0, ekstrede iki satır ve yürüyen bakiye.
  - Aynı iş emri olayı farklı kimlikle tekrar → tek taslak.
  - Garanti kısmi onayı → bayide taslak (vade 30), distribütör göremez; kesince distribütörde ayna alış; bayi ve öteki distribütör aynayı göremez; distribütör yarısını öder (kısmen ödendi); tahsilatı alış faturasına dağıtmak 422; bayi bir satırı iade eder → distribütörde alış iadesi aynası, iki taraftaki eş faturanın iade tutarı ve satır iade miktarı güncellenir; aynı satırı yeniden iade 422.
  - Organizasyonlar arası transfer teslim alınır → gönderende satış taslağı (2 × 125,50 = 251,00), kesince alıcıda alış.
  - Elle: tedarikçi carisi, alış taslağı ve düzenleme, kesim, vade tarihi, faturadan fazla ödeme → avans ve cari bakiyesi.
  - Kapsam: başka bayi ve distribütör göremez (403), platform görür ama yazamaz (403), teknisyenin muhasebe yetkisi yok, taslak silinir.
  - Liste filtreleri ve kiracı süzmesi.
- Önceki testlerin hepsi geçti (`TransferService` ve `OrganizationRef` değişiklikleri bir şey bozmadı). Toplam: 185 test (birim 88, mimari 7, entegrasyon 90).

## Nasıl denenir
1. Backend'i yeniden başlatın (migration ve seed kendiliğinden uygulanır).
2. `kadikoy.sahip` / `Test1234!` → Muhasebe → Faturalar. En üstte taslaklar. Bir iş emri taslağını açıp "Faturayı kes", sonra "Tahsil et": açık tutar hazır gelir.
3. Cari Hesaplar → müşteriyi açın: ekstrede fatura (borç) ve tahsilat (alacak), yürüyen bakiye.
4. Garanti kaynaklı bir taslağı kesin. `ege.admin` (ya da faturadaki distribütörün kullanıcısı) ile Faturalar → Alış: aynı tutarda ayna fatura, karşı numara bayinin numarası.
5. Yeni fatura → Alış → tedarikçi seçip birkaç satır; toplam canlı hesaplanır. Kesip "Öde" ile tutardan fazlasını girin: kalan avans olarak görünür.
6. Bir iş emrini tamamlayın: iş emri ekranında "Müşteri faturası taslağı hazırlanıyor…" birkaç saniye içinde fatura bağlantısına döner.

## Bilinen sınırlar
- Avans sonradan bir faturaya dağıtılamaz; tahsilat/ödeme iptali yok (ters kayıt elle).
- Ödemeler aynalanmaz; iki tarafın bakiyesi ödemeyi biri kaydedene kadar farklıdır.
- E-fatura, döviz, tevkifat, kur farkı yok. Fatura yazdırma/PDF yok.
- Fatura numarası her yıl sıfırlanmaz (yıl önekte, sayaç tek).
- Harici muhasebe programına aktarım 6b'de.

## Öğrenilenler
- **Olay → taslak → insan:** otomasyon, geri alınamaz adımı (kesmek) kullanıcıya bırakınca güvenli olur.
- **Aynı modül içinde olay gerekmez:** iki defterin kaydı aynı transaction'da daha güçlü bir garanti verir. Olay, modül sınırını geçerken gerekir.
- **Ertelenmiş kısıt (`DEFERRABLE INITIALLY DEFERRED`):** birbirini gösteren iki satırı, yabancı anahtarı kapatmadan aynı transaction'da yazmak.
- **Saklanan değil türetilen durum:** bakiye, açık tutar, ödeme durumu, vadesi geçmiş; hepsi kayıtlardan hesaplanır, çelişemez.
- **Pencere fonksiyonu:** `sum(...) over (order by ...)` ile yürüyen bakiye tek sorguda.
- **Para ve yuvarlama:** satır bazında kuruşa yuvarlama kuralı backend'de ve ekranda aynı olmalı; yoksa ekrandaki toplam ile kesilen tutar bir kuruş şaşar.
- **Kısmi tekil indeks:** "kaynak başına tek fatura" kuralı yalnızca olaydan gelen faturalar için (`where source_type in (...)`).
- **Postgres'te hata sonrası transaction:** tekil kısıt hatası yakalansa bile transaction iptal durumdadır; "dene, olmazsa oku" Postgres'te çalışmaz. Kafka'nın yeniden denemesine bırakmak daha doğru.
- **Tüketici grubu başına bir dinleyici:** aynı grup kimliğiyle farklı topic'leri dinleyen dinleyiciler bölüm atamasında birbirini etkiler; her dinleyiciye kendi grubu.
