# ADR-0017: Kafka dinleyicileri platform thread'de çalışır

- **Durum:** Kabul edildi ([ADR-0007](0007-java21-spring-boot-4.md)'deki sanal thread kararını daraltır)
- **Tarih:** 2026-12-19

## Bağlam
CI'da entegrasyon testleri iki kez, hata vermeden dondu. İkisi de Kafka dinleyicileri durdurulup yeniden başlatılırken oldu.

Aynı durum yerelde iki çekirdekle (`-Djdk.virtualThreadScheduler.parallelism=2`) yeniden üretildi: dinleyicileri art arda
durdurup başlatan geçici bir test, eski kodla 4 koşunun 4'ünde dondu. Thread dökümünde üç sanal thread birbirini bekliyordu:

| Thread | Elinde tuttuğu | Beklediği |
|---|---|---|
| A | Kafka istemcisinin JVM genelindeki tek kilidi (`AppInfoParser`, `synchronized`) ve 1. çekirdek | Log yazma sırası |
| B | 2. çekirdek | A'nın tuttuğu kilit |
| C | Log sırasında en öndeki yer | Çalışabileceği boş bir çekirdek |

Java 21'de `synchronized` içinde bekleyen sanal thread çekirdeğini bırakamaz ("pinning"). C çalışamadığı için sıra
ilerlemez, A kilidi bırakmaz, B beklemeye devam eder. Çekirdek sayısı azaldıkça olasılık artar.

Dökümlerin ikisinde B de kendi `synchronized` bloğunun (`AbstractCoordinator`) içinde log sırasını bekliyordu. Yani sorun
tek bir kilit değil, Kafka istemcisinin `synchronized` içinden log yazması.

Sorun teste özgü değil: uygulama aynı ayarla çalışıyor, az çekirdekli bir sunucuda açılırken ya da kapanırken de olabilir.

## Karar
- Kafka dinleyicileri normal (platform) thread'de çalışır (`MessagingConfig.platformThreadListeners`).
- HTTP istekleri ve zamanlanmış işler sanal thread'de kalır.
- `ListenerThreadIT` bu ayarı korur: Spring Boot, sanal thread'ler açıkken dinleyicileri de kendiliğinden sanal yapar.
- CI işlerine süre sınırı kondu; takılan bir koşu saatlerce beklemez.

## Değerlendirilen alternatifler
- **Sanal thread'leri tamamen kapatmak:** sorunu çözer, ama HTTP tarafındaki kazancı da götürür.
- **Java 25'e geçmek:** `synchronized` içinde beklemek Java 24'ten beri çekirdeği tutmuyor (JEP 491), yani asıl neden
  ortadan kalkar. Ayrı ve daha büyük bir değişiklik; geçildiğinde bu karar yeniden değerlendirilebilir.
- **Taşıyıcı thread sayısını artırmak:** olasılığı düşürür, kilitlenmeyi önlemez.
- **CI'da başarısız işi yeniden denemek:** sorunu gizler.

## Sonuçlar
- ➕ Dinleyiciler açılıp kapanırken bu yolla birbirini kilitleyemez. Aynı geçici test yeni kodla 4 koşuda 150'şer turu
  bitirdi (biri tek çekirdekle).
- ➕ Kayıp yok: dinleyici sayısı az ve sabit (grup başına bir), sanal thread burada bir şey kazandırmıyordu.
- ➖ Her dinleyici bir işletim sistemi thread'i tutar. Dinleyici sayısı yüzlere çıkarsa yeniden bakılmalı.
