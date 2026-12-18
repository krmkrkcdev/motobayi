# Aşama 2: Katalog (catalog)

## Amaç
Distribütörün ticari verisini modellemek: marka, model, yedek parça, işçilik süresi ve ücreti, garanti kuralları.
İş emri (4) ve garanti (5) aşamaları fiyatı ve kapsamı buradan alacak.

## Ne yapıldı
- **Marka ve model.**
  - Model kategorisi var.
  - Elektrikli modelde motor hacmi yok; diğerlerinde 49–2000 cc.
- **Yedek parça.**
  - Kod, ad, grup, birim, liste fiyatı ve KDV oranı (0/1/10/20).
  - Uyumlu modeller tanımlanır; "evrensel" sarf malzemesi her modele uyar.
- **İşçilik ("flat rate"):** standart süre × geçerli saat ücreti.
  - Süre model bazında değişebilir.
  - Ücret varsayılan ya da bayiye özel olabilir ve yürürlük tarihiyle eklenir; silinmez, güncellenmez.
- **Garanti kuralı.**
  - Her modelin genel kuralı var: ay ve km.
  - Parça grubu için istisna tanımlanabilir (ör. akü 36 ay, lastik 6 ay / 5.000 km).
  - Kontrol sonucu: kapsamda / süre doldu / km aşıldı.
- **Servis politikası:** distribütör bazında ayarlar (ör. fotoğraf zorunluluğu). İş emri aşamasında kullanılacak.
- **Arama:** PostgreSQL `pg_trgm` ile ad ya da kod içinde, Türkçe büyük/küçük harf duyarsız (`ŞANZIMAN` = `şanzıman`).
- **Ekranlar:** Yedek Parçalar, Marka ve Modeller, İşçilik (ücret hesaplayıcı dahil), Garanti Kuralları (kontrol ve politika sekmeleri).
- **Sentetik veri** (`tools/seed/generate_catalog.py`):
  - 3 marka, 12 model, 520 parça, 34 işçilik operasyonu, 36 garanti kuralı.
  - Farklı tarihlerde ve bayilere özel saat ücretleri.

## Kararlar
- Ayrıntı: [ADR-0009](../adr/0009-katalog-modeli.md).
- **Her kaydın sahibi bir distribütör.**
  - Okuma: bayi, bağlı olduğu distribütörlerin kataloglarını görür.
  - Yazma: yalnızca sahibi olan distribütör.
  - Platformun katalog yetkisi bu yüzden VIEW'a indirildi (V0103).
- **Tutarlılık:** bir distribütörün parçası başka distribütörün modeline bağlanamaz (422).
- **Fiyat geçmişi:** ücretler değiştirilmez, yeni tarihle eklenir. Geçmiş iş emirlerinin hesabı sonradan değişmez.
- **Gizlilik:** bayi, diğer bayilerin pazarlıklı ücretini göremez.
- **Kayıp güncelleme hatası:** politika ilk kez kaydedilirken iki kullanıcının değişikliği üst üste yazılabiliyordu. Testte bulundu ve düzeltildi. Önce varsayılan kayıt yazılıyor, değişiklik sürüm kontrollü bir güncelleme olarak uygulanıyor.

## Testler
- `CatalogIT` (19 test):
  - kiracı kapsamı;
  - Türkçe arama ve `%` gibi joker karakterlerin kaçırılması;
  - sayfa boyutu sınırı;
  - model filtresi;
  - sürüm çakışmasında 409;
  - başka distribütörün modeline bağlamada 422;
  - işçilik ücreti hesabı (ör. 0,93 saat × 950 ₺ = 883,50 ₺);
  - ücret görünürlüğü;
  - garanti istisnası;
  - genel kuralın silinememesi.
- Birim testleri (23): parça, işçilik, garanti çözümleme ve kiracı kuralları.

## Nasıl denenir
1. `anadolu.admin` ile giriş yap.
2. **Yedek Parçalar:** "BALATA" ara ve K400A modeline göre filtrele.
3. **İşçilik → ücret hesapla:** Kadıköy için bayiye özel ücret görünür.
4. **Garanti Kuralları → kontrol:** VE3 için akü 36 ay.

## Bilinen sınırlar
- Para birimi yalnızca TRY.
- Parça fotoğrafı ve dökümanı yok.

## Öğrenilenler
- **Trigram indeksi:** `LIKE '%balata%'` normalde tüm tabloyu tarar. `pg_trgm` GIN indeksi bu aramayı indeksle yapar (EXPLAIN ile doğrulandı).
- **Optimistic locking:** kilit tutmadan "sen okuduktan sonra biri değiştirdi mi?" diye sürüm numarasıyla kontrol etmek.
- **Etkin tarihli veri:** fiyatı güncellemek yerine yürürlük tarihiyle yeni satır eklemek, geçmişi denetlenebilir yapar.
- **N+1 sorgu:** 20 parçalık bir sayfa için 20 ayrı model sorgusu yerine toplu yükleme.
