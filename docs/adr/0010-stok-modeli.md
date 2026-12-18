# ADR-0010: Stok modeli: defter, FIFO maliyet, satır kilidi ve transfer

- **Durum:** Kabul edildi
- **Tarih:** 2026-12-19

## Bağlam
- Bayilerin birden fazla deposu olabilir. Distribütörün merkez deposu vardır.
- Maliyet yöntemi FIFO'dur: önce giren parti önce çıkar, çıkışın maliyeti o partinin maliyetidir.
- Aynı parçanın son adedini iki danışman aynı anda bir iş emrine ekleyebilir. Stok asla eksiye düşmemeli.
- Organizasyonlar arası transfer (merkez → bayi, bayi ↔ bayi) bir satıştır: 6. aşamada satış ve alış faturası üretecek.
- Distribütör, bağlı bayilerin stoğunu yalnızca **kendi parçaları** için ve **yalnızca adet** olarak görür.

## Kararlar

### 1. Üç tablo: bakiye, lot ve defter
- `stock_item`: depo + parça başına eldeki (`on_hand`) ve rezerve (`reserved`) adet. Kullanılabilir = eldeki − rezerve.
- `stock_lot`: her girişin kalan adedi ve birim maliyeti (FIFO katmanı).
- `stock_movement`: yalnızca eklenen defter. Düzeltme de yeni bir harekettir. Bakiye bu tablodan yeniden hesaplanabilir.
- Kural veritabanında da yazılı: `check (on_hand >= 0 and reserved <= on_hand)`. Uygulamada bir hata olsa bile tutarsız veri yazılamaz.

### 2. Eşzamanlılık: Redis kilidi değil, veritabanı satır kilidi
İlk planda Redis kilidi vardı. Uygulamada vazgeçildi:
- Stok değişikliği zaten bir PostgreSQL transaction'ı içinde. `SELECT … FOR UPDATE` ile alınan kilit **aynı transaction'la birlikte** bırakılır. Kilit ile veri her zaman birlikte doğrudur.
- Redis kilidinin bir süresi (TTL) vardır. Transaction uzun sürer ya da uygulama duraklarsa (GC) kilit süresi dolar ve ikinci işlem araya girer. Bunu önlemek için "fencing token" gerekir. Bu karmaşıklık burada hiçbir şey kazandırmaz.
- Kilit sırası sabittir (depo, parça ID'sine göre). İki transfer aynı parçaları ters sırada kilitleyip birbirini sonsuza kadar beklemez (deadlock).
- Kanıt: `InventoryIT.concurrentReservationsNeverOversell`. Kullanılabilir adetten 5 fazla paralel rezervasyon denenir; tam 5'i reddedilir.

Redis yine de cache olarak kalır (ADR-0008).

### 3. Transfer kuralları
- **Aynı organizasyon:** tek adımda çıkış + giriş (`COMPLETED`). Maliyet lotlarla aynen taşınır. Şirket içinde değer yaratılmaz ya da kaybolmaz.
- **Organizasyonlar arası:** sevkte çıkış (`IN_TRANSIT`). Alıcı teslim alınca satır fiyatıyla giriş yapılır (`RECEIVED`). Teslimden önce gönderen iptal edebilir: mal, çıkıştaki FIFO maliyetleriyle geri girer (`CANCELLED`).
- Sevkiyat satış olduğu için `INVENTORY_TRANSFERS:APPROVE` ister. Depo personelinin EDIT yetkisi yalnızca şirket içi transfere yeter.
- **Ağ kuralı:** her parça için iki taraf da o parçanın distribütörü ya da ona bağlı bayi olmalı. EGE'nin bayisine ANADOLU parçası satılamaz.
- Alıcı, gönderenin maliyetini (dolayısıyla kârını) görmez.

### 4. Modül sınırı: tablolar arası JOIN yok
- Stok, parça adını ve fiyatını `catalog.api.PartCatalog` üzerinden toplu alır. Katalog tablolarına SQL ile erişmez.
- Bunun bedeli: depo stok listesinde arama ve sayfalama bellekte yapılır. Bir deponun satır sayısı katalog boyutuyla sınırlıdır (birkaç yüz). 8. aşamada ölçülecek; gerekirse parça adı stok tarafına okuma kopyası olarak alınır.
- Veritabanı bütünlüğü için `part_id` yine yabancı anahtardır. Şema seviyesinde bağımlılık kabul edilebilir; kod seviyesinde değil.

### 5. JPA yerine JdbcClient
Stok işlemleri satır kilidi, `ON CONFLICT DO NOTHING` ve toplama sorgularından oluşur. Bunları SQL'de açıkça görmek, ORM'in ne ürettiğini tahmin etmekten daha güvenlidir. Diğer modüller JPA kullanmaya devam eder.

### 6. Rezervasyon, iş emri modülüne açılan API'dir
`inventory.api.StockReservations`:
- `reserve`: adet ayrılır, depodan çıkmaz.
- `consume`: FIFO ile düşer ve maliyeti döner (iş emri kârlılığı için).
- `release`: ayrılan adet serbest bırakılır.

4. aşamada iş emri bu arayüzü kullanacak.

## Sonuçlar
- ➕ Stok eksiye düşemez. Bu kural hem uygulamada hem veritabanında korunur.
- ➕ Her adet ve her kuruşun izi defterde var.
- ➖ Popüler bir parçada kilit beklemesi olabilir. Kilit yalnızca o depo + parça satırında ve kısa süreli tutulur.
- ➖ Stok listesinde bellekte arama (bkz. 4).
- ⏭ Transferin faturaları 6. aşamada `stock_transfer` kaydından üretilecek.
