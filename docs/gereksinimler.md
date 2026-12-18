# Alan Gereksinimleri ve İş Kuralları

Bu belge, geliştirmeye başlamadan önce yapılan gereksinim görüşmesinin özetidir.
Kod ile bu belge çelişirse, belge güncellenir ve ilgili ADR'ye bağlantı verilir.

## Kiracılar ve roller
- Hiyerarşi: **Platform → Distribütör → Bayi**. Bir distribütörün birden çok bayisi,
  bir bayinin birden çok distribütörü olabilir (çoka-çok).
- Her marka bir distribütöre aittir. Kayıtlar (stok, iş emri, garanti) marka üzerinden distribütöre bağlanır.
- **Görünürlük:** Bayi yalnızca kendi verisini görür. Distribütör, bağlı bayilerinin *kendi markalarına ait*
  stok (adet) ve iş emri/garanti kayıtlarını görür.
- Roller: distribütör yöneticisi, distribütör garanti uzmanı, bayi sahibi, servis danışmanı,
  teknisyen, depo sorumlusu, muhasebe, platform yöneticisi.
- **Rol → sayfa/aksiyon yetkisi** bir admin ekranından yönetilir (Keycloak kimliği doğrular, yetkiler uygulama veritabanındadır).

## Katalog (distribütör yönetir)
- Marka, model, parça grubu, parça. Parça kodlarını **yalnızca distribütör** açar; bayi parça açamaz.
- Parça girişi marka/model uyumluluğuyla yapılır.
- İşçilik operasyonları (model bazlı standart süre) ve saat ücretleri distribütör tarafından yönetilir.
- Garanti kuralları: model bazlı **süre + km** sınırı; ayrıca parça grubuna özel kural tanımlanabilir.
- Distribütör politikası: iş emrinde **ön onay** zorunlu mu, **fotoğraf** zorunlu/seçmeli/yok.
- Her şey parametriktir; tek bir markaya veya distribütöre özel kod yoktur.

## Stok
- Her bayinin birden çok deposu olabilir; distribütörün merkez deposu da sistemdedir.
- Maliyet yöntemi **FIFO** (giriş lotları üzerinden).
- Minimum stok seviyesini distribütör belirler (bayi + parça bazında); altına düşünce uyarı.
- Transfer:
  - Aynı organizasyonun depoları arası → yalnızca stok hareketi.
  - Organizasyonlar arası (bayi↔bayi, merkez↔bayi) → satış + alış faturası **ve** stok hareketi
    (gönderen depodan çıkış → yolda → alıcı depoya giriş).

## İş emri
- Araç **şasi numarasıyla** takip edilir; km ve servis geçmişi tutulur.
- Durum akışı: Kabul → Teşhis → *(opsiyonel)* Distribütör onayı → Müşteri onayı → Parça bekliyor
  → İşlemde → Tamamlandı → Faturalandı/Teslim. İptal her açık durumdan mümkündür.
- Parça satıra eklenince **rezerve** edilir, iş emri tamamlanınca stoktan **düşülür** (FIFO),
  iptal edilirse rezervasyon **geri bırakılır**.
- **Karma ödeme:** her işçilik/parça satırının ödeyeni ayrıdır (müşteri / garanti / bayi).
- Fotoğraf her iş emrinde eklenebilir; zorunluluğu distribütör politikası belirler.

## Garanti
- Başvuru, iş emrindeki "garanti" satırlarından oluşur; kural kontrolü (süre/km/parça grubu) otomatiktir.
- Distribütör satır bazında **tam / kısmi onay** veya red verir.
- Sektör standardı: onaylanan tutar için **bayi distribütöre fatura keser**; iade varsa iade faturası kesilir.

## Muhasebe (ön muhasebe)
- Cari hesap açma (müşteri, bayi, distribütör, tedarikçi), cari ekstre ve bakiye.
- Fatura türleri: satış, alış, satış iade, alış iade. Merkez→bayi, bayi→merkez (iade) senaryoları.
- Organizasyonlar arası faturada karşı tarafta **ayna alış faturası** otomatik oluşur.
- Tahsilat/ödeme kaydı.
- Harici muhasebe programına aktarım: değiştirilebilir adapter + **simülatör** (ADR-0006).

## Raporlar
- Örnekler: açık iş emirleri (duruma göre), garanti onay oranı, FIFO stok değerlemesi,
  kritik stok, bayi bazında ciro, teknisyen verimliliği.

## Ölçek ve veri
- ~70 bayi, bayi başına günde ~20 iş emri, katalogda en az 500 parça.
- **Tüm veri sentetiktir**; kurgusal marka/distribütör/bayi adları kullanılır.
