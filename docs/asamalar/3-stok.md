# Aşama 3: Stok (inventory)

## Amaç
Bayi ve distribütör depolarındaki parça stoğunu takip etmek:
- adet ve FIFO maliyet,
- iş emri için rezervasyon,
- depolar ve organizasyonlar arası transfer,
- distribütörün belirlediği minimum stok uyarısı.

Temel kural: **stok asla eksiye düşmez**; aynı anda gelen istekler altında bile.

## Ne yapıldı
- **Depo:**
  - Bayilerin bir ya da birden fazla deposu var (Kadıköy: Ana Depo + Ataşehir Şube).
  - Distribütörün merkez deposu var.
- **Stok defteri:**
  - `stock_item` bakiyeyi tutar: eldeki, rezerve ve kullanılabilir adet.
  - `stock_lot` maliyet lotlarını tutar (FIFO).
  - `stock_movement` hareket defteridir; yalnızca eklenir.
- **Mal kabul:** distribütör, tedarikçiden gelen malı birim maliyetiyle merkez depoya girer; her satır yeni bir lot açar.
- **Transfer:**
  - **Aynı organizasyon:** tek adımda tamamlanır, maliyet lotlarla taşınır.
  - **Organizasyonlar arası:** sevk edilince "yolda" görünür. Alıcı teslim alınca satış fiyatıyla stoğuna girer. Teslimden önce gönderen iptal edebilir; mal aynı maliyetle geri girer.
  - **Ağ kuralı:** iki taraf da parçanın distribütörünün ağında olmalı.
  - **Numara:** `TR-2026-000001` biçiminde, veritabanı sırasıyla üretilir.
- **Rezervasyon API'si:** `inventory.api.StockReservations` (reserve / consume / release). 4. aşamada iş emri kullanacak.
- **Minimum stok:** distribütör, bağlı bayisi için kendi parçasının minimumunu belirler. Bayinin tüm depolarındaki toplam bu minimumun altına düşerse parça "kritik stok" listesine girer.
- **Görünürlük:**
  - Bayi kendi stoğunu maliyetiyle görür.
  - Distribütör, bayi deposunda yalnızca kendi parçalarının adedini görür; maliyeti göremez.
  - Alıcı, gönderenin maliyetini göremez.
- **Yeni modül API'leri:**
  - `catalog.api.PartCatalog`: parça özetleri.
  - `OrganizationDirectory.distributorsOf` / `dealersOf`: distribütör ağı.
- **Yetki:** distribütör yöneticisine `INVENTORY_STOCK:EDIT` verildi (V0104), çünkü mal kabul ve minimum stok onun işi.
- **Ekranlar:**
  - **Stok Durumu:** depo stoğu, hareket geçmişi çekmecesi, kritik stok, mal kabul, minimum belirleme.
  - **Transferler:** liste, satır detayı, yeni transfer, teslim al, iptal.
- **Sentetik veri** (`tools/seed/generate_inventory.py`): 9 depo, 1.120 bakiye, 1.594 lot, 25 minimum stok.
  - Merkezde her parça iki lotla açılır: biri ucuz, biri pahalı; FIFO ekranda görünsün diye.

## Kararlar
- Ayrıntı: [ADR-0010](../adr/0010-stok-modeli.md).
- **Redis kilidi yerine veritabanı satır kilidi** (planı değiştiren karar):
  - `SELECT … FOR UPDATE` ile alınan kilit, transaction ile birlikte bırakılır.
  - Redis kilidinin süresi dolabilir ve ikinci işlem araya girer.
  - Kilitler hep aynı sırayla alınır; böylece deadlock olmaz.
- **Kural veritabanında da yazılı:** `check (on_hand >= 0 and reserved <= on_hand)`.
- **Sevkiyat satıştır:** başka organizasyona gönderim `INVENTORY_TRANSFERS:APPROVE` ister. Depo sorumlusunun EDIT yetkisi yalnızca şirket içine yeter.
- **Modüller arası SQL JOIN yok:**
  - Parça adları katalog API'sinden toplu alınır.
  - Bedeli: stok listesinde arama ve sayfalama bellekte yapılır. Bir depoda birkaç yüz satır olduğu için kabul edildi.
- **JPA yerine `JdbcClient`:** kilit, `ON CONFLICT` ve toplama sorgularını SQL'de açıkça görmek için.

## Testler
- `InventoryIT` (15 test):
  - **Görünürlük:** maliyet gizliliği, distribütörün yalnızca kendi parçaları, ilgisiz bayiye 403, kritik stok filtresi.
  - **Transfer:**
    - şirket içinde maliyet aynen taşınır (çıkış maliyeti = giriş maliyeti);
    - sevkiyat için onay yetkisi gerekir;
    - yolda → teslim akışı ve yalnızca alıcının teslim alması;
    - iptalde aynı maliyetle iade;
    - ağ dışına satış 422;
    - yetersiz stok 422.
  - **Mal kabul ve minimum:** distribütör kabul eder, bayi edemez; minimum yalnızca bağlı bayi için belirlenir.
  - **Eşzamanlılık:** kullanılabilir adetten 5 fazla paralel rezervasyon denenir. Tam 5'i reddedilir, stok eksiye düşmez.
  - **Rezervasyon:** `consume` stoktan FIFO maliyetiyle düşer, `release` serbest bırakır.
- Birim testleri (11): FIFO tüketimi (10×100 + 5×120 = 1.600 ₺), bakiye kuralları, transfer durum geçişleri.
- Toplam: 110 test.

## Nasıl denenir
1. `anadolu.admin` ile **Stok Durumu**'na gir. Merkez depoda bir satıra tıkla: iki açılış lotu farklı maliyetlerle görünür.
2. Depo seçicide **Kadıköy Motor · Ana Depo**'yu seç: bilgi uyarısı çıkar, yalnızca ANADOLU parçaları görünür ve maliyet sütunu yoktur.
3. **Transferler → Yeni transfer:** merkezden Kadıköy'e sevk et. Transfer "Yolda" ve "Satış" olarak görünür.
4. `kadikoy.sahip` ile gir ve transferi **Teslim al**. Stok artar; maliyet sütununda satış fiyatı görünür.
5. **Kritik stok** sekmesi: Kadıköy'ün minimumun altındaki parçaları.

## Bilinen sınırlar
- **Fatura yok:** organizasyonlar arası transferin satış ve alış faturası 6. aşamada `stock_transfer` kaydından üretilecek.
- **Sayım ve düzeltme yok:** sayım farkı hareketi (fire, kayıp) henüz yok.
- **Bellekte arama:** stok listesinde arama bellekte yapılıyor; 8. aşamada ölçülecek.
- **Row-Level Security yok:** ADR-0008, stok tabloları gelince RLS eklemeyi öngörüyordu. Bu aşamada eklenmedi; izolasyon uygulama katmanında ve testlerle korunuyor. 8. aşamada ele alınacak.
- **Platform yetkisi:** platform yöneticisinin `INVENTORY_*` yetkileri sayfa seviyesinde EDIT/APPROVE. Kiracı kuralı platformun depo işlemi yapmasını zaten engelliyor, ama yetki tablosu bunu yansıtmıyor. Katalogda yapıldığı gibi VIEW'a indirilmesi 8. aşamada değerlendirilecek.

## Öğrenilenler
- **Defter (ledger):** bakiyeyi değiştirmek yerine hareketi eklemek; her adedin izi kalır.
- **FIFO:** önce giren lot önce çıkar. Çıkışın maliyeti tüketilen lotların toplamıdır.
- **Satır kilidi ve deadlock:** kilidi transaction'la birlikte tutmak, kilitleri hep aynı sırayla almak.
- **Kâr gizliliği:** satıcının maliyeti alıcıya, bayinin maliyeti distribütöre gösterilmez.
- **Modül sınırının bedeli:** JOIN yapmamak bağımsızlık kazandırır ama bazı sorguları belleğe taşır. Bu bilinçli bir takas.
