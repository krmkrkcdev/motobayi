# ADR-0001: Modüler monolit

- **Durum:** Kabul edildi
- **Tarih:** 2026-12-18

## Bağlam
Sistem ~70 bayi ve birkaç distribütöre hizmet verecek; yük bayi başına günde ~20 iş emri
(toplam ~1.400/gün). Tek bir ekip geliştiriyor. Modüller (iş emri, stok, garanti, muhasebe)
arasında güçlü iş bağları var: iş emri kapanınca stok düşer, garanti onaylanınca fatura oluşur.

## Karar
Tek deploy edilen bir **modüler monolit** kuruyoruz. İş modülleri ayrı Maven modülleri ve
ayrı Java paketleridir (`com.motobayi.<modül>`). Modüller birbirinin tablolarına erişmez;
yalnızca birbirinin açık API'sini çağırır veya olaylarını dinler.

## Sonuçlar
- ➕ Tek veritabanı transaction'ı mümkün: "stok düş + hareket yaz" gibi işlemler atomik.
- ➕ Operasyon basit: tek artifact, tek pipeline, ağ çağrısı/servis keşfi/dağıtık transaction yok.
- ➕ Sınırlar kodda net olduğu için, gerektiğinde bir modül (ör. raporlama) ayrı servise çıkarılabilir.
- ➖ Modüller birlikte ölçeklenir; bu ölçekte sorun değil.
- ➖ Disiplin gerekir; bu yüzden sınırlar ArchUnit testleriyle zorlanır (ADR-0003).

## Değerlendirilen alternatifler
- **Mikroservisler:** Bağımsız ölçekleme ve ekip özerkliği sağlar, ancak bu yük ve ekip
  büyüklüğünde dağıtık transaction (saga), ağ hataları, servis başına altyapı maliyeti getirir,
  karşılığında bir fayda sağlamaz.
- **Klasik katmanlı monolit:** En hızlı başlangıç, ancak modül sınırı olmadığı için zamanla
  "büyük çamur topu"na dönüşme riski yüksek.
