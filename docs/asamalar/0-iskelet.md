# Aşama 0: İskelet ve altyapı

## Amaç
İş kodu yazmadan önce projenin "kemiklerini" kurmak:
- modül yapısı ve mimari kurallar,
- yerel altyapı,
- hata modeli,
- CI.

Sonraki her aşama bu iskeletin üzerine modül ekler.

## Ne yapıldı
- **Maven çok modüllü yapı.**
  - `platform/shared-kernel`: framework'süz ortak yapı taşları: `Money`, `DomainException`, `NotFoundException`.
  - `app`: modülleri birleştirip çalıştıran uygulama.
  - Maven wrapper (`./mvnw`) eklendi; makinede Maven kurulu olması gerekmez.
- **Yerel altyapı (`compose.yaml`):** PostgreSQL, Redis, Kafka, Keycloak ve Grafana LGTM.
  - Portlar başka projelerle çakışmasın diye 15432, 16379, 18180 gibi yüksek değerlerde.
- **Hata modeli:** RFC 9457 `ProblemDetail` ve makinenin okuyabileceği bir `code` alanı (`GlobalExceptionHandler`):

  | Durum | HTTP |
  |---|---|
  | İş kuralı ihlali | 422 |
  | Yetki yok | 403 |
  | Kayıt yok | 404 |
  | Eşzamanlı değişiklik | 409 |
  | Geçersiz istek | 400 |

- **Gözlemlenebilirlik:**
  - Micrometer ve OTLP; Prometheus için `/actuator/prometheus`.
  - Loglarda `traceId` var.
- **Frontend iskeleti:** React 19, TypeScript, Vite, Ant Design ve TanStack Query.
  - Henüz yazılmamış sayfalar "yakında" ekranı gösterir.
- **CI (`.github/workflows/ci.yml`):** iki iş paralel çalışır.
  - Backend: `./mvnw verify` (birim, entegrasyon ve mimari testleri).
  - Frontend: tip kontrolü, lint ve build.

## Kararlar
| Konu | Karar | ADR |
|---|---|---|
| Dağıtım | Mikroservis değil, modüler monolit | [0001](../adr/0001-moduler-monolit.md) |
| Veritabanı | PostgreSQL | [0002](../adr/0002-postgresql.md) |
| Modül içi | Hexagonal: domain ← application ← adapter | [0003](../adr/0003-hexagonal-ve-modul-sinirlari.md) |
| İzleme | OpenTelemetry + Grafana LGTM | [0005](../adr/0005-gozlemlenebilirlik.md) |
| Muhasebe | Adapter + simülatör + Resilience4j (6. aşama) | [0006](../adr/0006-muhasebe-entegrasyonu.md) |
| Sürüm | Java 21 + Spring Boot 4 | [0007](../adr/0007-java21-spring-boot-4.md) |

**Migration aralıkları:** her modülün kendi Flyway numara aralığı var, böylece modüller birbirinin sırasını bozmaz.

| Aralık | Modül |
|---|---|
| V0001 | platform |
| V0100 | identity |
| V0200 | catalog |
| V0300 | inventory |
| V0400 | service |
| V0500 | warranty |
| V0600 | accounting |
| V0700 | reporting |
| V9xxx | Sentetik veri (`db/seed`, yalnızca dev/test) |

## Testler
- `ArchitectureTest` (ArchUnit) kuralları:
  - domain katmanında Spring/JPA yasak;
  - katman yönü korunur;
  - modüller arasında döngü yok;
  - başka bir modülden yalnızca `api` paketi kullanılabilir.
- `ApplicationIT`: sağlık ucu, ProblemDetail biçimi, OpenAPI ve Prometheus.
- Entegrasyon testleri gerçek PostgreSQL ile çalışır (Testcontainers). H2 gibi taklit bir veritabanı kullanılmaz.

## Nasıl denenir
```bash
docker compose up -d
```
```bash
./mvnw -pl app -am spring-boot:run
```
Ardından http://localhost:18080/actuator/health adresi `UP` dönmeli.

## Öğrenilenler
- **Modüler monolit:** tek uygulama olarak dağıtılır ama modül sınırları mikroservis kadar katıdır. Sınırlar sonradan ayrıştırmayı mümkün kılar.
- **Hexagonal mimari:** iş kuralları (domain) veritabanını ve web'i tanımaz. Test edilebilir ve framework değişince ayakta kalır.
- **Mimari kurallar test olarak:** "bu paket şunu kullanmasın" kuralı belgede kalırsa unutulur. Test olarak yazılırsa CI kırılır.
- **Hata sözleşmesi:** frontend hataları mesaj metnine göre değil `code` alanına göre işler.
