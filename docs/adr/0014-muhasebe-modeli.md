# ADR-0014: Muhasebe modeli: cari defter, ayna fatura, faturaya bağlı kapama

- **Durum:** Kabul edildi
- **Tarih:** 2026-12-19

## Bağlam
- Bayi müşteriye servis faturası keser. Bayi, garanti onayını distribütöre fatura eder. Distribütör bayiye parça gönderir ve faturalar.
- Bayi ve distribütör aynı platformda. Bir organizasyonun kestiği satış faturası, karşı tarafın defterinde alış faturasıdır. İki tarafın da aynı belgeyi elle girmesi hem iş kaybı hem tutarsızlık kaynağıdır.
- Faturalar başka modüllerde olan şeylerden doğar: iş emri (`service`), garanti kararı (`warranty`), stok transferi (`inventory`). Muhasebe bunları dinlemeli, bu modüller muhasebeyi bilmemeli.
- Gerçek bir e-fatura ya da GİB entegrasyonu yok (portfolyo projesi). Harici muhasebe programına aktarım 6b'de ([ADR-0006](0006-muhasebe-entegrasyonu.md)).

## Kararlar

### 1. Her organizasyonun kendi defteri; cari bu defterde bir hesap
- `account` satırı bir sahibe (`owner_id`) aittir. Aynı müşteri iki bayide iki ayrı cari, aynı bayi iki distribütörde iki ayrı caridir.
- Cari türleri: **müşteri**, **bayi**, **distribütör**, **tedarikçi**.
  - Platformda kayıtlı bayi/distribütörün carisi organizasyona bağlıdır (`ref_id`): ilk faturada kendiliğinden açılır ya da kullanıcı onu listeden seçip önceden açar. Adı ve vergi numarası kaynağından eşitlenir, ekranda düzenlenemez. Listede yalnızca ortak distribütörün ağındakiler vardır (stok transferiyle aynı kural).
  - Platformda kayıtlı olmayan bayi/distribütör adı yazılarak açılır; bağlı olmadığı için faturası aynalanmaz. Vergi numarası ağdaki kayıtlı bir organizasyona aitse reddedilir (`account.organization-registered`): aynı firmaya iki cari açılmasın.
  - *Değişiklik (2026-12-19, kullanıcı kararı):* ilk sürümde bu iki tür hiç elle açılamıyordu. Kullanımda engel olduğu için kaldırıldı (`V0603`). Bilinen sınır: adıyla açılmış bir bayi sonradan platforma katılırsa iki cari olur; birleştirme yok.
  - Müşteri carisi iş emri faturasında servis modülündeki müşteri kaydından açılır (`service.api.CustomerDirectory`). Platform dışı müşteri ve tedarikçi elle açılır.
- Bakiye saklanmaz, **defterden hesaplanır** (`ledger_entry`). Ekstre, pencere fonksiyonuyla yürüyen bakiye verir: `sum(debit - credit) over (order by date, created_at, id)`.

### 2. Fatura iki aşamalı: taslak → kesildi (kullanıcı kararı)
```
olay / elle ─→ DRAFT ─ kes ─→ ISSUED ─┬─ tahsilat/ödeme (faturaya dağıtılır)
                 │                     └─ iade (kısmi, satır satır)
                 └─ sil (yalnızca elle açılmış taslak)
```
- **Olaylar taslak üretir, insan keser:** iş emri tamamlanınca müşteri satırlarından, garanti kararında onaylanan tutardan, transfer teslim alınınca gönderenin defterinde. Kesmek geri alınamaz bir adım olduğu için kullanıcının onayına bırakılır.
- **Olaydan gelen taslağın satırları ve carisi kilitli** (`invoice.source-locked`): tutar kaynak belgeden gelir; değiştirmek iki modülü çelişkiye düşürür. Vade ve not değişebilir.
- **Numara ve tarih kesimde verilir:** taslağın numarası ve tarihi yoktur (veritabanında `check` kısıtı: taslak ⇔ numara boş ⇔ tarih boş). Silinen taslak numara serisinde boşluk bırakmaz. Biçim `SF-2026-000001` (satış), `AF` (alış), `SIF` (satış iadesi), `AIF` (alış iadesi).
- **Kesilen fatura değişmez.** Düzeltme iade faturasıyla yapılır.
- **Kaynak başına tek fatura:** `(owner_id, source_type, source_id)` üzerinde kısmi tekil indeks. Tüketici olayı iki kez alsa da ikinci taslak oluşmaz (idempotency'nin ikinci savunması; birincisi `processed_event`).

### 3. Organizasyonlar arası fatura: ayna fatura kendiliğinden işlenir (kullanıcı kararı)
```
Kadıköy (bayi)                          Anadolu (distribütör)
SF-2026-000012  Satış  1.200 ₺  ──kes──→ AF-2026-000013  Alış  1.200 ₺ (ayna)
  counterpart = AF-…-013                   counterpart = SF-…-012, mirror = true
```
- Karşı taraf platformdaysa, satış faturası kesildiği **aynı transaction'da** karşı tarafın defterine alış faturası olarak yazılır. Satırlar kopyalanır; her ayna satırı asıl satırı gösterir (`source_line_id`).
- İki fatura birbirini gösterir. Döngüsel yabancı anahtar `DEFERRABLE INITIALLY DEFERRED`: kontrol commit anında yapılır, sıra önemli değildir.
- **Neden olayla değil aynı transaction'da:** iki kayıt aynı modülde ve aynı veritabanında. Olay, modül sınırını geçmek için gerekir; burada iki defter arasında "biri var, öteki yok" anının hiç olmaması daha değerli.
- **Ödeme aynalanmaz:** her taraf kendi tahsilatını ya da ödemesini kaydeder. Para gerçekte bir kez hareket eder ama iki taraf da kendi bankasından görür; birinin kaydı ötekinin defterine yazılmaz. Mutabakat bilerek kapsam dışı.

### 4. İade: satır satır, kısmi, hemen kesilir
- Kesilmiş faturanın satırlarından miktar seçilir. Satırın `returned_quantity` alanı artar; `between 0 and quantity` kısıtı fazlasını veritabanında da engeller.
- İade faturası taslak olmadan **hemen kesilir**: bir düzeltme kaydıdır, ayrı onay adımı iş getirmez.
- Asıl fatura aynalıysa iade de aynalanır ve karşı taraftaki eş faturanın satır iade miktarları aynı transaction'da güncellenir (`pairLinesWith`).
- İadenin iadesi yoktur (`invoice.return-of-return`).

### 5. Tahsilat ve ödeme faturaya bağlı kapanır (kullanıcı kararı)
- Bir tahsilat/ödeme kaydı, carinin açık faturalarına parça parça dağıtılır (`payment_allocation`). Faturanın açığı `toplam - ödenen - iade` olarak hesaplanır; ödeme durumu (ödenmedi / kısmen / ödendi) bundan türetilir, ayrıca saklanmaz.
- Tahsilat yalnızca satış faturasını, ödeme yalnızca alış faturasını kapatır (`payment.invoice-mismatch`). Faturanın açığından fazlası dağıtılamaz (`payment.over-allocation`).
- **Dağıtılmayan kısım avanstır:** defterde cariye yazılır ama hiçbir faturayı kapatmaz. Sonraki bir faturaya dağıtma bilerek sonraki iş.
- Kayıt değiştirilmez ve silinmez. Yanlış kayıt ters yönlü yeni kayıtla düzeltilir.

### 6. Defter yönü
| Kayıt | Borç (karşı taraf bize borçlanır) | Alacak (biz borçlanırız) |
|---|---|---|
| Satış faturası, alış iadesi | ✓ | |
| Alış faturası, satış iadesi | | ✓ |
| Tahsilat | | ✓ |
| Ödeme | ✓ | |
- Bakiye `borç − alacak`: artıysa karşı taraf borçlu (B), eksiyse biz borçluyuz (A).

### 7. Kapsam ve yetki
- Organizasyon yalnızca kendi defterini görür ve değiştirir (`accounting.not-visible`, `accounting.not-owner`). Distribütör, bayisinin defterini göremez; kendi defterindeki aynayı görür.
- Platform yöneticisi her defteri görür, hiçbirine yazamaz (`accounting.platform-readonly`): muhasebe kaydı kiracının sorumluluğudur.
- Sayfa yetkileri: `ACCOUNTING_ACCOUNTS`, `ACCOUNTING_INVOICES`, `ACCOUNTING_PAYMENTS` (görüntüle/düzenle).

### 8. Kalıcılık: JPA değil JdbcClient
- Fatura, satırları ve toplamlarıyla birlikte bir bütün (aggregate) olarak kaydedilir: güncelle (sürüm kontrolüyle), satırları sil ve yeniden ekle.
- Listeler hesaplanmış alanlarla (açık tutar, ödeme durumu, vade geçmiş toplam) SQL'de üretilir. Bu sorgular SQL olarak daha okunur; ORM eşlemesi bir şey kazandırmaz.
- Toplamlar (net, KDV, genel) satırlarla birlikte saklanır: listeler satırları toplamak zorunda kalmaz, kesilen faturanın tutarı da kural değişse bile değişmez.
- Para kuruşa satır bazında yuvarlanır (önce satır neti, sonra satır KDV'si); ekran da aynı kuralı uygular, böylece ekrandaki toplam kesilen toplamla aynı olur.

## Sonuçlar
- ➕ Bayi ile distribütörün defterleri tanım gereği tutarlı: tek kesim iki kaydı birden üretir.
- ➕ Muhasebe, diğer modüllere yalnızca olaylarla ve `api` paketindeki okuma arayüzleriyle bağlı. Muhasebe çökse de iş emri tamamlanır; olaylar bekler.
- ➕ Kesilmiş belge değişmez, defter yalnızca eklenir: geçmiş her zaman yeniden üretilebilir.
- ➖ Ödemeler aynalanmadığı için iki tarafın bakiyesi, biri ödemeyi kaydedip öteki etmeyene kadar farklı görünür.
- ➖ Avansın sonradan faturaya dağıtılması, kur farkı, döviz, tevkifat, e-fatura yok.
- ➖ Fatura numarası yıl içinde değil, tüm yıllar boyunca tek sayaçtan ilerler (yıl önekte). Yıl başında sıfırlama sonraki iş.
