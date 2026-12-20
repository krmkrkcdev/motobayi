# Mimari Karar Kayıtları (ADR)

Her önemli teknik karar bir ADR olarak yazılır: bağlam, karar, sonuçlar ve değerlendirilen alternatifler.
Kararlar silinmez; değişirse yeni bir ADR eskisini "yerini aldı" olarak işaretler.

| No | Başlık | Durum |
|---|---|---|
| [0001](0001-moduler-monolit.md) | Modüler monolit | Kabul edildi |
| [0002](0002-postgresql.md) | Veritabanı olarak PostgreSQL | Kabul edildi |
| [0003](0003-hexagonal-ve-modul-sinirlari.md) | Hexagonal mimari ve ArchUnit ile korunan modül sınırları | Kabul edildi |
| [0004](0004-java17-spring-boot-3.md) | Java 17 ve Spring Boot 3.5 | Yerini aldı (0007) |
| [0005](0005-gozlemlenebilirlik.md) | OpenTelemetry + Grafana LGTM ile gözlemlenebilirlik | Kabul edildi |
| [0006](0006-muhasebe-entegrasyonu.md) | Harici muhasebe aktarımı: adapter + simülatör + Resilience4j | Kabul edildi, uygulandı (6b) |
| [0007](0007-java21-spring-boot-4.md) | Java 21 ve Spring Boot 4 | Kabul edildi |
| [0008](0008-kimlik-ve-yetkilendirme.md) | Kimlik doğrulama, yetkilendirme ve kiracı kapsamı | Kabul edildi |
| [0009](0009-katalog-modeli.md) | Katalog modeli: kiracı kapsamı, işçilik fiyatı, garanti kuralları | Kabul edildi |
| [0010](0010-stok-modeli.md) | Stok modeli: defter, FIFO, satır kilidi, transfer | Kabul edildi |
| [0011](0011-is-emri-modeli.md) | İş emri modeli: durum akışı, fiyat kopyası, karma ödeme, stok bağlantısı | Kabul edildi |
| [0012](0012-on-onay-fotograf-servis-gecmisi.md) | Distribütör ön onayı, fotoğraf deposu ve servis geçmişi | Kabul edildi |
| [0013](0013-garanti-basvurusu-ve-olaylar.md) | Garanti başvurusu ve modüller arası olaylar (outbox + Kafka) | Kabul edildi |
| [0014](0014-muhasebe-modeli.md) | Muhasebe modeli: cari defter, ayna fatura, faturaya bağlı kapama | Kabul edildi |
| [0015](0015-raporlama-okuma-modelleri.md) | Raporlama: ayrı okuma modülü, materialized view ve anlık sorgu | Kabul edildi |
| [0016](0016-saglamlastirma.md) | Sağlamlaştırma: istek sınırı, güvenlik başlıkları, veri saklama, kaynak sınırları | Kabul edildi |
| [0017](0017-kafka-dinleyicileri-platform-thread.md) | Kafka dinleyicileri platform thread'de çalışır | Kabul edildi |
| [0018](0018-sunucu-kurulumu.md) | Sunucu kurulumu: tek alan adı, tek makine, Docker Compose | Kabul edildi |
