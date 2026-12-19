# Aşama belgeleri

Proje küçük adımlarla ilerliyor. Her aşamanın sonunda testler geçer, kod `main`'e merge edilir ve
burada bir belge yazılır. Belgeler aynı şablonu izler:

1. **Amaç:** bu aşama hangi sorunu çözüyor?
2. **Ne yapıldı:** modüller, tablolar, API'ler, ekranlar.
3. **Kararlar:** neden böyle yapıldı? Ayrıntı ADR'lerde.
4. **Testler:** neyi, nasıl kanıtlıyoruz?
5. **Nasıl denenir:** hangi kullanıcıyla, hangi ekranda?
6. **Bilinen sınırlar:** bilerek ertelenenler.
7. **Öğrenilenler:** bu aşamanın kavramları.

| Aşama | Belge | Merge |
|---|---|---|
| 0 | [İskelet ve altyapı](0-iskelet.md) | `1bb7f20` |
| 1 | [Kimlik ve yetkilendirme](1-kimlik.md) | `856019f` |
| 2 | [Katalog](2-katalog.md) | [#1](https://github.com/krmkrkcdev/motobayi/pull/1) |
| 3 | [Stok](3-stok.md) | [#2](https://github.com/krmkrkcdev/motobayi/pull/2) |
| 4a | [İş emri](4a-is-emri.md) | [#3](https://github.com/krmkrkcdev/motobayi/pull/3) |
| 4b | [Ön onay, fotoğraf, servis geçmişi](4b-on-onay-fotograf.md) | [#4](https://github.com/krmkrkcdev/motobayi/pull/4) |
| 5 | [Garanti başvurusu, outbox + Kafka](5-garanti.md) | [#5](https://github.com/krmkrkcdev/motobayi/pull/5) |
| 6a | [Muhasebe: cari, fatura, ayna fatura, tahsilat](6a-muhasebe.md) | (6-8 birlikte) |
| 6b | [Dış muhasebe aktarımı (Resilience4j)](6b-muhasebe-aktarimi.md) | (6-8 birlikte) |
| 7 | [Raporlar: okuma modelleri ve pano](7-raporlar.md) | (6-8 birlikte) |
| 8 | [Performans ve sağlamlaştırma](8-performans-ve-saglamlastirma.md) | (6-8 birlikte) |

Tüm aşamalarda geçerli kurallar:
- Şirkete ait kod ya da gerçek müşteri verisi yoktur. Veriler `tools/seed` altındaki üreticilerle sentetik olarak oluşturulur.
- Hiçbir marka, model ya da fiyat koda gömülmez; hepsi veridir (parametrik yapı).
- Uygulanmış bir migration değiştirilmez. Düzeltme yeni bir migration'dır.
