# PikeRO: Çok Markalı Servis ve Bayi Yönetim Platformu

Birden çok distribütör ve markaya hizmet veren, bayilerin servis (iş emri), garanti, yedek parça
stoğu ve ön muhasebe işlemlerini yönettiği çok kiracılı (multi-tenant) bir platform.

> Tüm veriler sentetiktir. Marka, distribütör ve bayi adları kurgusaldır.

## Mimari

**Modüler monolit** ([ADR-0001](docs/adr/0001-moduler-monolit.md)). Her modülün içi
**hexagonal** ([ADR-0003](docs/adr/0003-hexagonal-ve-modul-sinirlari.md)) ve sınırlar ArchUnit testleriyle korunuyor.

```mermaid
flowchart LR
    UI[React + TypeScript<br/>Ant Design] -->|JWT| API
    KC[Keycloak<br/>OAuth2 / OIDC] -.token.-> UI
    subgraph API[Spring Boot - modüler monolit]
        direction TB
        identity[identity<br/>kiracı, rol, sayfa yetkisi]
        catalog[catalog<br/>marka, model, parça, işçilik, garanti kuralı]
        inventory[inventory<br/>depo, FIFO, rezervasyon, transfer]
        service[service<br/>araç, iş emri, ön onay, servis geçmişi]
        warranty[warranty<br/>garanti başvurusu, satır kararı]
        accounting[accounting<br/>cari, fatura, tahsilat]
        reporting[reporting<br/>raporlar, materialized view]
    end
    API --> PG[(PostgreSQL)]
    API --> R[(Redis<br/>cache)]
    API --> S3[(S3 uyumlu depo<br/>iş emri fotoğrafları)]
    UI -.imzalı adres.-> S3
    API <--> K[[Kafka<br/>outbox olayları]]
    service -.iş emri tamamlandı.-> K
    warranty -.garanti kararı.-> K
    inventory -.transfer teslim alındı.-> K
    K -.taslak başvuru.-> warranty
    K -.fatura taslağı.-> accounting
    accounting -.fatura kesildi.-> K
    K --> EXP[Muhasebe aktarımı<br/>Resilience4j + simülatör]
    PG -.okuma modelleri<br/>5 dk'da bir yenilenir.-> reporting
    API -.OTLP.-> O[Grafana LGTM<br/>metrik, iz, log]
```

## Teknoloji yığını

| Alan | Seçim |
|---|---|
| Backend | Java 21 (sanal thread'ler), Spring Boot 4.2, Spring Data JPA / Hibernate 7, Maven (çok modüllü) ([ADR-0007](docs/adr/0007-java21-spring-boot-4.md)) |
| Veritabanı | PostgreSQL 17, Flyway, rapor için materialized view ([ADR-0002](docs/adr/0002-postgresql.md), [ADR-0015](docs/adr/0015-raporlama-okuma-modelleri.md)) |
| Mesajlaşma | Kafka (KRaft), transactional outbox, idempotent consumer, DLT ([ADR-0013](docs/adr/0013-garanti-basvurusu-ve-olaylar.md), [ADR-0014](docs/adr/0014-muhasebe-modeli.md)) |
| Cache | Redis (stok kilidi PostgreSQL satır kilidiyle, bkz. ADR-0010) |
| Dosya | S3 API (AWS SDK v2); yerelde SeaweedFS, imzalı kısa süreli adresler ([ADR-0012](docs/adr/0012-on-onay-fotograf-servis-gecmisi.md)) |
| Güvenlik | Spring Security, OAuth2 + JWT (Keycloak), rol → sayfa yetkisi, kiracı izolasyonu |
| Dayanıklılık | Resilience4j: dış sistem için timeout/retry/circuit breaker, kullanıcı başına istek sınırı ([ADR-0006](docs/adr/0006-muhasebe-entegrasyonu.md), [ADR-0016](docs/adr/0016-saglamlastirma.md)) |
| API | REST, OpenAPI (springdoc), RFC 9457 Problem Details hata modeli |
| Gözlemlenebilirlik | Micrometer, OpenTelemetry, Grafana LGTM ([ADR-0005](docs/adr/0005-gozlemlenebilirlik.md)) |
| Test | JUnit 6, AssertJ, Testcontainers, ArchUnit |
| Arayüz tasarımı | [docs/tasarim.md](docs/tasarim.md): renk, yazı tipi, yoğunluk, bileşen kuralları |
| Frontend | React 19, TypeScript, Vite, Ant Design, TanStack Query, Recharts |
| CI | GitHub Actions |

## Hızlı başlangıç

Gereksinimler: Docker, **Java 21**, Node 22+. Maven kurmaya gerek yok, `./mvnw` kendini indirir.

macOS'ta birden çok JDK varsa:

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
```

```bash
# 1) Altyapı: PostgreSQL, Redis, Kafka, Keycloak, Grafana LGTM, S3 uyumlu dosya deposu (SeaweedFS)
docker compose up -d

# 2) Backend (http://localhost:18080), sentetik veriyle (dev profili)
./mvnw -pl app -am spring-boot:run

# 3) Frontend (http://localhost:15173)
cd frontend && npm install && npm run dev
```

### Adresler

Port kuralı: standart portun başına "1" eklenir, böylece makinedeki diğer projelerle çakışmaz.

| Servis | Adres | Giriş |
|---|---|---|
| Frontend | http://localhost:15173 | |
| Backend API | http://localhost:18080 | |
| Swagger UI | http://localhost:18080/swagger-ui.html | |
| Keycloak | http://localhost:18180 | admin / admin |
| Dosya deposu (S3 API) | http://localhost:18333 | motobayi / motobayi-dev-secret |
| Grafana | http://localhost:13000 | admin / admin |
| Kafka UI | http://localhost:18085 | |
| PostgreSQL | localhost:15432 | motobayi / motobayi |
| Redis | localhost:16379 | |

### Sentetik test kullanıcıları

Giriş sayfası ana akıştaki beş kullanıcıyı listeler (`admin`, `anadolu.admin`, `anadolu.garanti`, `kadikoy.sahip`,
`kadikoy.teknisyen`); birine tıklamak o kullanıcıyla giriş yapar. Diğerleriyle kullanıcı adı yazılarak girilir. Tüm
kullanıcıların şifresi `Test1234!` (yalnızca yerel geliştirme; kaynak: `infra/keycloak/motobayi-realm.json`). Liste
Keycloak'ın yerel giriş temasındadır (`infra/keycloak-theme/`, `demo-users.js`) ve yalnızca `localhost`'ta görünür.

| Kullanıcı | Organizasyon | Rol |
|---|---|---|
| `admin` | PikeRO Platform | Platform Yöneticisi |
| `anadolu.admin` | Anadolu Moto Dağıtım (distribütör) | Distribütör Yöneticisi |
| `anadolu.garanti` | Anadolu Moto Dağıtım (distribütör) | Distribütör Garanti Uzmanı |
| `ege.admin` | Ege Motor Distribütörlük (distribütör) | Distribütör Yöneticisi |
| `kadikoy.sahip` | Kadıköy Motor (bayi) | Bayi Sahibi |
| `kadikoy.danisman` | Kadıköy Motor (bayi) | Servis Danışmanı |
| `kadikoy.teknisyen` | Kadıköy Motor (bayi) | Teknisyen |
| `kadikoy.depo` | Kadıköy Motor (bayi) | Depo Sorumlusu |
| `kadikoy.muhasebe` | Kadıköy Motor (bayi) | Muhasebe |
| `bornova.sahip` | Bornova Moto (bayi) | Bayi Sahibi |

Keycloak realm'i yalnızca ilk açılışta içe aktarılır. Realm dosyası değişirse:

```bash
docker compose rm -sf keycloak
docker compose exec postgres psql -U motobayi -c "drop database keycloak" -c "create database keycloak owner motobayi"
docker compose up -d keycloak
```

Giriş temasından önce kurulmuş bir ortamda veriyi silmeden temayı açmak için:

```bash
docker compose up -d keycloak   # tema klasörünü bağlar
docker compose exec keycloak sh -c '/opt/keycloak/bin/kcadm.sh config credentials --server http://localhost:8080 --realm master --user admin --password admin --config /tmp/kc && /opt/keycloak/bin/kcadm.sh update realms/motobayi -s loginTheme=motobayi --config /tmp/kc; rm -f /tmp/kc'
```

## Testler

```bash
./mvnw test     # Birim ve mimari testleri (Docker gerekmez)
./mvnw verify   # + Testcontainers entegrasyon testleri (Docker gerekir)
```

- `*Test` → birim testleri (Surefire)
- `*IT` → gerçek PostgreSQL/Kafka/Redis ile entegrasyon testleri (Failsafe)
- `ArchitectureTest` → mimari kurallar (domain'de framework yasağı, katman yönü, döngüsüz modüller)

## Proje yapısı

```
├── app/                    Çalıştırılabilir uygulama: modülleri birleştirir, ortak yapılandırma, mimari testler
├── platform/shared-kernel/ Ortak, framework'süz yapı taşları (Money, DomainException)
├── modules/
│   ├── identity/           Organizasyon, kullanıcı, rol → sayfa yetkisi, Keycloak entegrasyonu
│   ├── catalog/            Marka, model, parça, işçilik süresi ve ücreti, garanti kuralı, servis politikası
│   ├── inventory/          Depo, stok defteri, FIFO maliyet, rezervasyon, transfer, minimum stok
│   └── service/            Araç, müşteri, iş emri akışı, işçilik ve parça satırları, karma ödeme
├── frontend/               React + TypeScript arayüzü
├── tools/seed/            Sentetik veri üreticileri (sabit tohumlu, tekrarlanabilir)
├── infra/                  Docker Compose için yapılandırma (Keycloak realm, PostgreSQL init)
├── docs/
│   ├── gereksinimler.md    Alan gereksinimleri ve iş kuralları
│   ├── asamalar/           Aşama belgeleri (her aşamanın özeti ve öğrenilenler)
│   └── adr/                Mimari karar kayıtları
├── deploy/                 Sunucu kurulumu: Docker imajları, compose, nginx, kurulum betiği
└── compose.yaml            Yerel altyapı
```

## Yol haritası

| Aşama | İçerik | Durum |
|---|---|---|
| 0 | İskelet, altyapı, CI, hata modeli, gözlemlenebilirlik | ✅ |
| 1 | identity: Keycloak, kiracı izolasyonu, rol → sayfa admin ekranı | ✅ |
| 2 | catalog: marka, model, parça, işçilik, garanti kuralları | ✅ |
| 3 | inventory: depo, FIFO, rezervasyon, transfer, minimum stok | ✅ |
| 4a | service: araç, müşteri, iş emri akışı, karma ödeme, stok rezervasyonu | ✅ |
| 4b | service: distribütör ön onayı, fotoğraf (S3 uyumlu depo), servis geçmişi | ✅ |
| 5 | warranty: olayla taslak başvuru (outbox + Kafka), satır bazında tam/kısmi onay, ek bilgi, başvuru süresi | ✅ |
| 6a | accounting: cari, fatura (olaydan taslak), ayna fatura, iade, faturaya bağlı tahsilat/ödeme | ✅ |
| 6b | accounting: harici muhasebe aktarımı (simülatör + Resilience4j: timeout, retry, circuit breaker) | ✅ |
| 7 | reporting: açık iş emri, garanti onay oranı, FIFO stok değeri, kritik stok, ciro, servis verimliliği (materialized view + grafikler) | ✅ |
| 8 | Performans ve sağlamlaştırma: istek sınırı, güvenlik başlıkları, outbox temizliği, trigram/kısmi indeks, gzip, kod bölme, yük testi | ✅ |

## Belgeler

- [Sunucuya kurma: pikero.devposs.com, nginx, sertifika, güncelleme](deploy/README.md)
- [Alan gereksinimleri ve iş kuralları](docs/gereksinimler.md)
- [Mimari karar kayıtları (ADR)](docs/adr/README.md)
- [Aşama belgeleri: her aşamada ne yapıldı, neden, nasıl denenir](docs/asamalar/README.md)
- [Sade rehber: sistem, Kafka, aşamalar, tasarım ve Java teknolojileri](docs/rehber/README.md) ([PDF](docs/rehber/PikeRO-Rehberi.pdf))
- [Java teknolojileri: kodda nerede, ne iş yapıyor (diyagramlarla)](docs/java-teknolojileri.md) ([PDF](docs/rehber/Java-Teknolojileri.pdf))
- [Arayüz tasarımı: renk, yazı tipi, bileşen kuralları](docs/tasarim.md)
- [Performans ölçümleri ve yük testi](docs/asamalar/8-performans-ve-saglamlastirma.md) (`perf/` klasörü)
