# ADR-0011: İş emri modeli: durum akışı, fiyat kopyası, karma ödeme ve stok bağlantısı

- **Durum:** Kabul edildi
- **Tarih:** 2026-12-19

## Bağlam
- Bayi servise gelen aracı kabul eder, teşhis koyar, müşteriye fiyat verir, onay alır, işi yapar ve teslim eder.
- Bir iş emrinde işçilik ve parça satırları vardır. Bazı satırları müşteri öder, bazılarını garanti karşılar, bazılarını bayi üstlenir (ikram, iç iş).
- Parça stoktan çıkar. Stokta yoksa iş emri parçayı bekler.
- Katalogdaki fiyatlar ve işçilik ücretleri zamanla değişir. Müşteriye bildirilen fiyat değişmemeli.
- Araç tek bir kayıttır: başka bayide servis görmüş bir araç aynı şasi numarasıyla bulunur.
- Distribütör kendi markasındaki iş emirlerini izler, ama müşterinin kişisel verisini ve bayinin maliyetini görmez.

## Kararlar

### 1. Durum makinesi domain'de
```
RECEIVED → DIAGNOSIS → AWAITING_CUSTOMER_APPROVAL → (WAITING_PARTS →) IN_PROGRESS → COMPLETED → DELIVERED
                ↑                 │                        │                │
                └──── revise ─────┴────────────────────────┴────────────────┘
açık her durumdan → CANCELLED (neden zorunlu)
```
- Geçiş kuralları `WorkOrder` sınıfındadır; servis katmanı yalnızca dış dünyayı (katalog, stok) bağlar. Kurallar Spring olmadan birim testiyle sınanır.
- İlk satır eklenince kabul otomatik olarak teşhise geçer.
- Müşteri onayı kaydedilirken stokta olmayan parça varsa iş emri `WAITING_PARTS`'a, yoksa `IN_PROGRESS`'e gider.
- Tek uç: `POST /work-orders/{id}/actions/{action}`. Her işlem, istemcinin gördüğü `version` ile gelir; arada başkası değiştirdiyse 409.

### 2. Satırlar onaydan sonra kilitli, değişiklik "revize" ile
- Satırlar yalnızca `RECEIVED` ve `DIAGNOSIS`'te değişir.
- Müşteriye fiyat bildirildikten sonra satır eklemek, müşterinin onaylamadığı bir tutar demektir. Bu yüzden değişiklik için iş emri `revise` ile teşhise döner; müşteri onayı silinir ve yeniden alınır.

### 3. Fiyat kopyası (snapshot)
- Satır eklenirken ad, kod, birim fiyat, KDV oranı ve parça grubu katalogdan **kopyalanır**.
- Katalog fiyatı sonradan değişse de açık iş emrinin tutarı değişmez. Eski iş emri, eklendiği günün fiyatıyla okunur.
- İşçilik ücreti: süre (modele özel ya da varsayılan) × bayinin o tarihteki saat ücreti (`ServiceCatalog.laborPrice`).
- İşçilik KDV oranı distribütörün servis politikasındadır (`labor_vat_rate`, varsayılan %20). Parçalarda oran parça kartından gelir. Oran koda gömülmez (parametrik yapı).

### 4. Karma ödeme: her satırın ödeyeni
- Her satırda `payer`: `CUSTOMER`, `WARRANTY` ya da `DEALER`. Toplamlar ödeyene göre ayrı hesaplanır.
- Ayrı "garanti iş emri" açmak yerine tek iş emrinde karışık satırlar: gerçek hayatta aynı ziyarette garantili ve ücretli iş birlikte yapılır.
- `WARRANTY` satırı eklenirken katalogdaki garanti kuralı (süre + km, parça grubu istisnası) kontrol edilir; kapsam dışıysa 422 ve neden (süre doldu / km aşıldı / kural yok).
- 5. aşamada garanti satırları distribütöre garanti başvurusu olur; 6. aşamada müşteri satırları faturaya dönüşür.

### 5. Stok bağlantısı: ekleyince ayır, tamamlayınca düş
- Parça satırı eklenince seçilen bayi deposunda rezerve edilir (`StockReservations.tryReserve`).
- Stok yetmezse satır yine eklenir ama "rezervesiz" kalır. "Parça stoğunu kontrol et" eksikleri yeniden dener.
- Satır silinince ya da iş emri iptal edilince rezervasyon bırakılır.
- Tamamlanınca rezervasyonlar FIFO ile stoktan düşer, maliyet satıra yazılır. Parça kârı = liste tutarı − FIFO maliyeti (yalnızca bayi görür).

**Neden `tryReserve` hata fırlatmıyor?** Spring'de aynı transaction'a katılan bir metot exception fırlatırsa, yakalansa bile transaction "yalnızca geri alınabilir" (rollback-only) olarak işaretlenir ve iş emri kaydı da geri alınır. Stok yetersizliği burada bir hata değil, beklenen bir durumdur. Bu yüzden sonuç `Optional` ile döner.

### 6. Görünürlük
- **Bayi:** kendi iş emirleri, müşteri bilgisi, maliyet ve kâr.
- **Distribütör:** yalnızca kendi markasındaki ve kendi ağındaki bayilerin iş emirleri; müşteri adı, telefon ve maliyet yok. Değişiklik yapamaz.
- **Başka bayinin müşterisi:** "bulunamadı" (kaydın varlığı bile sızdırılmaz).
- **Araç arama:** yalnızca kullanıcının çalıştığı markalar. Başka markanın aracı "bulunamadı" görünür.

### 7. Persistence: JPA + satır senkronu
- İş emri ve satırları tek bir aggregate olarak JPA ile saklanır (`@OneToMany`, `orphanRemoval`). Satırlar id ile eşlenir: silinen kaldırılır, var olan güncellenir, yeni eklenir.
- Yalnızca bir satır değiştiğinde de (ör. rezervasyon) iş emrinin `@Version`'ı artmalı. Bunun için her kayıtta `updated_at` güncellenir; iş emri satırı "kirli" olur ve sürüm artar.
- Liste ekranı okuma modelidir: iş emri, araç ve müşteri tek SQL'de birleştirilir (hepsi aynı modülün tabloları). Bayi adı kimlik modülünün API'sinden alınır.

## Sonuçlar
- ➕ Müşteriye söylenen fiyat sonradan değişmez; onaylanmamış tutar iş emrine giremez.
- ➕ Garanti ve ücretli işler aynı iş emrinde, ayrı toplamlarla.
- ➕ Stok tutarlılığı ADR-0010'daki satır kilidine dayanır; iş emri ek kilit gerektirmez.
- ➖ Fiyat kopyası, katalogdaki bir yazım düzeltmesinin açık iş emirlerine yansımaması demektir. Bilinçli tercih.
- ⏭ Distribütör ön onayı, fotoğraflar ve servis geçmişi 4b'de.
