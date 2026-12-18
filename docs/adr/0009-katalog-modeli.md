# ADR-0009: Katalog modeli: kiracı kapsamı, işçilik fiyatı ve garanti kuralları

- **Durum:** Kabul edildi
- **Tarih:** 2026-12-19

## Bağlam
- Katalog (marka, model, parça, işçilik, garanti kuralları) **distribütörün** ticari verisidir.
- Bir bayi birden fazla distribütörle çalışabilir; her birinin kataloğunu ayrı ayrı görür.
- İş emri (4. aşama) ve garanti (5. aşama) modülleri işçilik fiyatını ve garanti kapsamını katalogdan alacak.

## Kararlar

### 1. Her katalog kaydının sahibi bir distribütördür
- Parça, parça grubu, işçilik ve ücret tablolarında `distributor_id` vardır. Model ise markası üzerinden distribütöre bağlıdır.
- Okuma: platform her şeyi, distribütör kendini, bayi bağlı olduğu distribütörleri görür (`CatalogScope`).
- Yazma: yalnızca sahibi olan distribütör. Sayfa yetkisi (`CATALOG_PARTS:EDIT`) tek başına yetmez. Platform yöneticisinin katalog yetkisi bu yüzden VIEW'a indirildi (V0103).
- Kayıtlar arası tutarlılık: bir distribütörün parçası başka bir distribütörün modeline bağlanamaz. İstemci yabancı bir model ID'si gönderse bile istek 422 ile reddedilir.

### 2. İşçilik: standart süre × geçerli saat ücreti ("flat rate")
- Operasyonun varsayılan süresi vardır. Model bazında farklı süre tanımlanabilir (ör. adventure modelde fren balatası daha uzun sürer).
- Saat ücreti varsayılan (tüm bayiler) ya da bayiye özel olabilir. Kural: o tarihte yürürlükte olan bayiye özel ücret, yoksa varsayılan ücret.
- Ücretler **silinmez ve güncellenmez**; yeni yürürlük tarihiyle eklenir. Geçmiş tarihli ücret girilemez. Böylece geçmiş iş emirlerinin hesabı sonradan değişmez (fiyat geçmişi = denetlenebilirlik).
- Bayi, diğer bayilerin pazarlıklı ücretini görmez.

### 3. Garanti kuralı: model geneli + parça grubu istisnası
- Her modelin bir genel kuralı vardır: süre (ay) ve km sınırı (boş = sınırsız). Parça grubu için istisna tanımlanabilir (ör. akü 6 ay, lastik 5.000 km).
- Çözümleme: parça grubuna özel kural varsa o, yoksa genel kural. Süre ve km birlikte kontrol edilir; hangisi önce dolarsa garanti biter.
- Modelin genel kuralı silinemez; yalnızca değiştirilebilir.

### 4. Arama: PostgreSQL pg_trgm
- Parça adı veya kodu içinde arama (`lower(name) LIKE '%balata%'`) normal B-tree indeksi kullanamaz. Trigram GIN indeksi bu aramayı indeksler (`EXPLAIN` ile doğrulandı).
- Türkçe büyük/küçük harf: ad sütunu ICU `tr-TR` sıralamasında. Aranan metin Java'da Türkçe kurallarla küçültülür. Kodlar ASCII olduğu için dil bağımsız küçültülür (yoksa "I" → "ı" olur ve eşleşmez).
- Elasticsearch gibi ayrı bir arama sunucusu düşünüldü. Birkaç bin parça için gereksiz bir işletim yükü getireceği için kullanılmadı.

### 5. Sentetik veri bir üreticiden gelir
- `tools/seed/generate_catalog.py` kurgusal markalar, 12 model, 520 parça, işçilik süreleri ve garanti kuralları üretir.
- Sabit tohum ve uuid5 kullanılır: betik her çalıştığında aynı SQL çıkar. Testler ve ekran görüntüleri tekrarlanabilir olur.

## Sonuçlar
- ➕ Çok distribütörlü yapı katalogda baştan çözüldü; stok ve iş emri modülleri aynı kapsam kuralını kullanacak.
- ➕ Fiyat ve garanti kararları saf domain kodunda; birim testleriyle hızlı ve kapsamlı test ediliyor.
- ➖ Ücret geçmişi büyüdükçe "o günkü ücret" sorgusu bellek yerine SQL'e taşınmalı. Şu an distribütör başına birkaç kayıt var.
- ➖ İş emri ve garanti modülleri katalogu kullanmaya başlayınca `catalog.api` paketinde dar bir arayüz açılacak (4. aşama).
