# Aşama 4a: İş emri (service)

## Amaç
Bayinin servis sürecini uçtan uca yönetmek: aracı şasi numarasıyla bulmak ya da kaydetmek, müşteriyi seçmek, iş emri açmak, işçilik ve parça eklemek, müşteri onayı almak, işi tamamlayıp teslim etmek.

Aşama 4 iki parçaya bölündü:
- **4a (bu belge):** araç, müşteri, iş emri akışı, işçilik ve parça satırları, karma ödeme, stok rezervasyonu.
- **4b:** distribütör ön onayı, fotoğraflar (S3 uyumlu depo), markadaki servis geçmişi özeti ([belge](4b-on-onay-fotograf.md)).

## Ne yapıldı
- **Yeni modül `modules/service`.** Katalog ve stok modüllerine yalnızca `api` paketlerinden bağlanır.
- **Araç:**
  - Şasi numarası (VIN) 17 karakterdir; I, O, Q harfleri kullanılmaz.
  - Plaka Türk biçimindedir (il kodu 01–81 + harf + rakam).
  - Garanti başlangıcı gelecekte olamaz. Km geri gidemez.
  - Araç platformda tek kayıttır; başka bayide servis görmüş araç da bulunur.
- **Müşteri:** bayiye aittir. Telefon `05xxxxxxxxx` biçimine çevrilir. Arama ad ya da telefonla yapılır (Türkçe harfler doğru eşleşir).
- **İş emri akışı:**
  - Kabul → Teşhis → Müşteri onayı → (Parça bekliyor →) İşlem → Tamamlandı → Teslim.
  - İptal her açık durumdan yapılabilir; neden zorunludur.
  - Numara `IE-2026-000001` biçimindedir.
- **Satırlar:**
  - İşçilik: işlem, modele göre süre × bayinin saat ücreti. KDV oranı distribütör politikasından gelir.
  - Parça: yalnızca aracın markasından, aktif ve modele uyan parçalar.
  - Fiyat, ad ve KDV satıra kopyalanır (snapshot).
- **Karma ödeme:** her satırda ödeyen (müşteri / garanti / bayi). Toplamlar ödeyene göre ayrılır. Garanti satırı katalogdaki garanti kuralıyla kontrol edilir.
- **Stok:**
  - Parça eklenince depoda ayrılır. Stok yoksa satır "stokta yok" olarak eklenir.
  - Silme ya da iptal rezervasyonu bırakır.
  - Tamamlama parçayı FIFO ile düşer ve maliyeti satıra yazar.
- **Eşzamanlılık:** her değişiklik `version` ile gelir; arada başkası değiştirdiyse 409.
- **Katalog değişikliği:** servis politikasına **işçilik KDV oranı** eklendi (`V0201`, varsayılan %20). Ekranı: Garanti Kuralları → Servis politikası.
- **Ekranlar:**
  - **İş Emirleri:** durum filtresi, iş emri no / şasi / plaka araması. Bayi müşteri adını görür, distribütör bayi adını.
  - **Yeni iş emri:** şasi no ile ara; yoksa aracı kaydet. Müşteri ara ya da ekle, depo ve şikâyet gir.
  - **İş emri detayı:** durum adımları, işlem butonları, satırlar, işçilik/parça ekleme, ödeyene göre toplamlar, parça kârı.
- **Sentetik veri** (`tools/seed/generate_service.py`): 150 müşteri, 210 araç.
  - E-postalar `.test` uzantılıdır, telefonlar `000` bloğuyla kurgusaldır.
  - Şasi numaraları kurgusal üretici kodlarıyla üretilir.

## Kararlar
Ayrıntı: [ADR-0011](../adr/0011-is-emri-modeli.md).
- **Satırlar müşteri onayından sonra kilitli.** Değişiklik için "Revize et" ile teşhise dönülür ve onay yeniden alınır; müşterinin onaylamadığı bir tutar iş emrine giremez.
- **Fiyat kopyası:** katalog fiyatı değişse de müşteriye verilen fiyat değişmez.
- **Tek iş emrinde karma ödeme:** ayrı bir "garanti iş emri" açmak yerine. Gerçek hayatta aynı ziyarette ikisi birlikte yapılır.
- **`tryReserve` exception yerine `Optional` döner:** Spring'de katılınan transaction'da fırlatılan hata, yakalansa bile tüm transaction'ı geri almaya işaretler.
- **İşçilik KDV oranı politikada:** parçada oran parça kartındadır, işçilikte distribütöre göre değişebilir. Kodda sabit yok.
- **Distribütör izler, değiştiremez:** müşteri adı, telefon ve maliyet ona gösterilmez.

## Testler
- `WorkOrderIT` (11 test):
  - **Akış:**
    - parça eklenince ayrılır, tamamlanınca FIFO maliyetiyle düşer;
    - stok yoksa parça bekler, iptal rezervasyonu bırakır;
    - onaydan sonra satır eklenemez, revize ile açılır;
    - eski sürümle değişiklik 409;
    - km geri gidemez.
  - **Kurallar:**
    - süresi dolmuş araçta garanti satırı 422, yeni araçta kabul;
    - modele uymayan ve başka markanın parçası 422;
    - işçilik KDV oranı politikadan gelir.
  - **Kiracı:**
    - distribütör kendi markasının iş emrini müşteri bilgisi olmadan görür, değiştiremez;
    - başka distribütör ve başka bayi 403;
    - bayi hizmet vermediği markanın aracını kaydedemez ve göremez;
    - başka bayinin müşterisiyle iş emri açılamaz.
- Birim testleri (11): durum akışı, parça bekleme, satır kilidi, ödeyene göre toplamlar, VIN / plaka / telefon normalizasyonu.
- Toplam: 132 test.

## Nasıl denenir
1. `kadikoy.sahip` ile gir → **İş Emirleri → Yeni iş emri**.
2. Şasi no `NKAK400A0TA000001` → **Bul**. Kartal K400 Adventure görünür.
3. Müşteri ara (ör. "Yılmaz"), depo seç, şikâyet yaz → **İş emri aç**.
4. Detayda **İşçilik ekle**: bir fren işlemi, ödeyen "Garanti". Süre modele göre gelir.
5. **Parça ekle**: depoda olan bir parça "Ayrıldı", olmayan "Stokta yok" görünür.
6. **Müşteri onayına gönder** → **Müşteri onayladı**. Eksik parça varsa durum "Parça bekliyor" olur.
7. **Revize et** ile satırları değiştir, yeniden onay al → **Tamamla** → **Müşteriye teslim et**. Tamamlanınca FIFO maliyeti ve parça kârı görünür.
8. `anadolu.admin` ile aynı iş emrini aç: müşteri bilgisi ve maliyet görünmez, işlem butonları yoktur.

## Bilinen sınırlar
- **Ön onay, fotoğraf, servis geçmişi:** 4b'de.
- **Fatura ve garanti başvurusu yok:** müşteri satırları 6. aşamada faturaya, garanti satırları 5. aşamada başvuruya dönüşecek.
- **Teknisyen ataması ve süre takibi yok.**
- **Müşteri ekranı ayrı değil:** müşteri yalnızca iş emri açarken aranır ve eklenir; ayrı bir müşteri listesi ekranı sonraki aşamalarda.

## Öğrenilenler
- **Durum makinesi:** geçiş kurallarını tek sınıfta toplamak ve framework'süz test etmek.
- **Snapshot fiyat:** belge, oluşturulduğu anın fiyatını taşır; katalog yalnızca yeni belgeleri etkiler.
- **Aggregate ve optimistic locking:** alt kayıt değişince ana kaydın sürümünü artırmak (`updated_at` dokunuşu).
- **Spring transaction tuzağı:** katılınan transaction'da fırlatılan hata rollback-only işaretler; beklenen durumlar exception değil sonuç değeri olmalı.
- **Kişisel veri sınırı:** aynı kayıt farklı rollere farklı alanlarla gösterilir.
