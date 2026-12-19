# MotoBayi'de Java teknolojileri: nerede, ne iş yapıyor?

Bu belge, projede kullanılan her Java teknolojisinin **kodda hangi dosyada durduğunu** ve **hangi sorunu çözdüğünü**
diyagramlarla anlatır. Her başlıkta önce "neden", sonra "nerede", en sonda kısa bir kod parçası var.
Diyagramlar Mermaid ile çizildi; GitHub bunları doğrudan çizer.

İçindekiler:
1. [Büyük resim](#1-büyük-resim)
2. [Java 21: sanal thread, record, pattern matching](#2-java-21)
3. [Spring Boot 4 ve modüler monolit](#3-spring-boot-4-ve-modüler-monolit)
4. [Hexagonal mimari ve ArchUnit](#4-hexagonal-mimari-ve-archunit)
5. [Spring Web MVC, Bean Validation, Problem Details](#5-web-katmanı)
6. [Spring Security, OAuth2/JWT, Keycloak](#6-güvenlik)
7. [Kalıcılık: JPA ve JDBC birlikte](#7-kalıcılık-jpa-ve-jdbc)
8. [Flyway: şema sürümleme](#8-flyway)
9. [Redis cache](#9-redis-cache)
10. [Kafka, transactional outbox, idempotency, DLT](#10-kafka-ve-outbox)
11. [Resilience4j: dış sisteme dayanıklılık ve istek sınırı](#11-resilience4j)
12. [S3 (AWS SDK v2) ile dosya](#12-s3-ile-dosya)
13. [Zamanlanmış işler (@Scheduled)](#13-zamanlanmış-işler)
14. [Gözlemlenebilirlik: Micrometer, OpenTelemetry](#14-gözlemlenebilirlik)
15. [OpenAPI (springdoc)](#15-openapi)
16. [Test: JUnit 6, AssertJ, Testcontainers, ArchUnit](#16-test)
17. [Bir isteğin yolculuğu (hepsi bir arada)](#17-bir-isteğin-yolculuğu)
18. [Özet tablo](#18-özet-tablo)

---

## 1. Büyük resim

```mermaid
flowchart TB
    UI["React arayüz"] -->|"HTTP + JWT"| SEC

    subgraph APP["Spring Boot 4 uygulaması (tek JAR, Java 21)"]
        direction LR
        WEB["Web MVC<br/>Controller, Validation,<br/>Problem Details"]
        SEC["Spring Security<br/>JWT, @PreAuthorize,<br/>istek sınırı"]
        MOD["İş modülleri<br/>identity, catalog, inventory, service,<br/>warranty, accounting, reporting"]
        MSG["platform/messaging<br/>outbox, relay, idempotency"]
        SEC --> WEB --> MOD --> MSG
    end

    MOD -->|"JPA / JDBC"| PG[("PostgreSQL 17<br/>Flyway şeması")]
    MOD -->|"@Cacheable"| RD[("Redis")]
    MOD -->|"AWS SDK v2"| S3[("S3 / SeaweedFS")]
    MSG -->|"KafkaTemplate"| KF[["Kafka"]]
    KF -->|"@KafkaListener"| MOD
    MOD -->|"Resilience4j"| EXT["Dış muhasebe<br/>(simülatör)"]
    SEC -->|"JWKS"| KC["Keycloak"]
    APP -.->|"OTLP"| OBS["Grafana LGTM"]
```

Uygulama **tek bir Spring Boot süreci**. İçeride modüller birbirinden ayrık, dışarıda altı altyapı bileşeni var
(PostgreSQL, Redis, Kafka, S3, Keycloak, Grafana). Dış muhasebe sistemi gerçek değil, uygulama içindeki bir simülatör
(`SimulatedAccountingSystem`).
Aşağıdaki her başlık bu resmin bir parçasını büyütüyor.

---

## 2. Java 21

### 2.1 Sanal thread'ler (virtual threads)
**Sorun:** Klasik modelde her HTTP isteği bir işletim sistemi thread'i tutar. İstek veritabanını, Kafka'yı ya da dış
muhasebeyi beklerken thread boşta bekler; havuz (ör. 200 thread) dolunca yeni istekler kuyruğa girer.
**Çözüm:** Sanal thread JVM'in yönettiği çok hafif bir thread'dir. Beklemeye geçtiğinde taşıyıcı (gerçek) thread'i bırakır.
Binlerce istek aynı anda beklese de birkaç gerçek thread yeter.

```mermaid
flowchart LR
    subgraph Klasik["Platform thread"]
        R1["İstek 1"] --> T1["OS thread 1<br/>DB bekliyor ⏳"]
        R2["İstek 2"] --> T2["OS thread 2<br/>DB bekliyor ⏳"]
        R3["İstek 201"] --> Q["Kuyrukta 🚫"]
    end
    subgraph Sanal["Sanal thread"]
        V1["İstek 1 → VT"] -.->|"beklerken bırakır"| C1["Taşıyıcı 1"]
        V2["İstek 2 → VT"] -.-> C1
        V3["İstek 10.000 → VT"] -.-> C2["Taşıyıcı 2"]
    end
```

| Nerede | Ne yapıyor |
|---|---|
| [`app/src/main/resources/application.yml`](../app/src/main/resources/application.yml) `spring.threads.virtual.enabled: true` | Tomcat istekleri ve `@Scheduled` işler sanal thread'de çalışır. Kafka dinleyicileri bilerek platform thread'de ([ADR-0017](adr/0017-kafka-dinleyicileri-platform-thread.md)) |
| [`ResilientAccountingExport.java`](../modules/accounting/src/main/java/com/motobayi/accounting/adapter/out/export/ResilientAccountingExport.java) | `Executors.newVirtualThreadPerTaskExecutor()`: dış sisteme her çağrı kendi sanal thread'inde, süre sınırı (TimeLimiter) bu thread'i bekler |

**Dikkat edilen yan etki:** Thread artık sınır olmadığı için sınır başka yere taşındı: bağlantı havuzu (`hikari.maximum-pool-size: 20`)
ve kullanıcı başına istek sınırı ([ADR-0016](adr/0016-saglamlastirma.md)).

### 2.2 Record'lar
Yaklaşık **90 dosyada** `record` var: DTO'lar, olaylar, değer nesneleri, rapor satırları. Record değişmezdir,
`equals/hashCode/toString` kendiliğinden gelir, yapıcıda doğrulama yapılabilir.

| Örnek | Rolü |
|---|---|
| [`accounting/adapter/in/web/Dtos.java`](../modules/accounting/src/main/java/com/motobayi/accounting/adapter/in/web/Dtos.java) | İstek/yanıt gövdeleri; alanlarda `@NotEmpty`, `@Size` |
| [`reporting/application/port/ReportQueries.java`](../modules/reporting/src/main/java/com/motobayi/reporting/application/port/ReportQueries.java) | Rapor satırları (`WarrantyMonth`, `TurnoverParty`...) |
| [`reporting/application/ReportScope.java`](../modules/reporting/src/main/java/com/motobayi/reporting/application/ReportScope.java) | Kim hangi veriyi görür: `platform()`, `distributor()`, `dealer()` soru metotları (kapsam bu türden mi?) |

### 2.3 Switch ifadeleri ve pattern matching
```java
// accounting/domain/InvoiceType.java: ayna fatura türü (bayinin satışı = distribütörün alışı)
return switch (this) {
    case SALES -> PURCHASE;
    ...
};

// shared/domain/Money.java: instanceof ile tip kontrolü ve değişken bağlama tek adımda
return o instanceof Money m && amount.equals(m.amount) && currency.equals(m.currency);
```
`default` dalı olmayan bir switch ifadesi enum'un tüm değerlerini kapsamazsa derleyici hata verir: yeni bir fatura türü
eklenince `mirror()` derlenmez, unutulmaz. (`default` yazılan switch'lerde bu koruma yoktur.)

---

## 3. Spring Boot 4 ve modüler monolit

**Neden mikroservis değil?** Tek ekip, tek veritabanı, işlemler arası tutarlılık (iş emri + stok + fatura) önemli.
Modüler monolit, mikroservisin sınırlarını (modül = paket + Maven modülü) dağıtık sistemin bedelini ödemeden verir
([ADR-0001](adr/0001-moduler-monolit.md)).

```mermaid
flowchart TB
    APPM["app<br/>(bootstrap: main, cache, hata yönetimi, OpenAPI)"]
    subgraph Modules["modules/"]
        ID["identity"]; CAT["catalog"]; INV["inventory"]; SRV["service"]
        WAR["warranty"]; ACC["accounting"]; REP["reporting"]
    end
    subgraph Platform["platform/"]
        SK["shared-kernel<br/>Money, DomainException, sayfalama"]
        MS["messaging<br/>Outbox, Relay, ProcessedEvents"]
    end
    APPM --> Modules
    INV & SRV & WAR --> CAT
    SRV --> INV
    WAR --> SRV
    ACC --> INV & SRV & WAR
    CAT & INV & SRV & WAR & ACC & REP --> ID
    Modules --> SK
    SRV & WAR & ACC & INV --> MS
```

Modüller arasındaki her ok, yalnızca hedef modülün `api` paketine gider.

| Spring Boot starter | Hangi modül | Ne için |
|---|---|---|
| `webmvc`, `validation` | 7 iş modülü (`validation` reporting'de yok) | REST uçları, girdi doğrulama |
| `security`, `oauth2-resource-server` | identity (+ her modülde `@PreAuthorize`) | JWT doğrulama, yetki |
| `data-jpa` | identity, catalog, service, warranty | Zengin, ilişkili kayıtlar (rol-yetki, iş emri-satır) |
| `jdbc` | inventory, accounting, reporting, messaging (service'te fotoğraf kayıtları da JDBC ile) | Kilit, toplu güncelleme, rapor SQL'i |
| `flyway` | app | Şema sürümleme |
| `data-redis`, `cache` | identity (ayarı app'teki `CacheConfig`'de) | Kullanıcı ve yetki önbelleği |
| `kafka` | platform/messaging | Olay yayını ve tüketimi |
| `restclient` | identity | Keycloak yönetim API'si |
| `opentelemetry`, `actuator` | app | İz, metrik, sağlık |

---

## 4. Hexagonal mimari ve ArchUnit

Her modül aynı üç katmana ayrılır ([ADR-0003](adr/0003-hexagonal-ve-modul-sinirlari.md)). **Bağımlılık hep içe doğru:** domain hiçbir şeyi bilmez, uygulama katmanı yalnızca
"port" denen arayüzleri bilir, adaptörler bu arayüzleri uygular. (`reporting` yalnızca okuma yaptığı için onda `domain` paketi yok.)

```mermaid
flowchart LR
    subgraph IN["adapter/in (sürücü)"]
        C["web: Controller"]; L["messaging: @KafkaListener"]; S["scheduling: @Scheduled"]
    end
    subgraph APPL["application"]
        SVC["*Service<br/>(iş akışı, @Transactional)"]
        P["port/<br/>(arayüzler)"]
    end
    subgraph DOM["domain"]
        D["WorkOrder, Invoice, Fifo,<br/>WarrantyClaim, Money<br/>(saf Java)"]
    end
    subgraph OUT["adapter/out (sürülen)"]
        J["persistence: JPA / JDBC"]; K["messaging: Outbox*Publisher"]; X["export: Resilience4j"]; ST["storage: S3"]
    end
    C & L & S --> SVC
    SVC --> D
    SVC --> P
    J & K & X & ST -.->|"uygular"| P
```

Örnek, servis modülü:
- `domain/`[`WorkOrder.java`](../modules/service/src/main/java/com/motobayi/service/domain/WorkOrder.java): durum geçişleri, satır ekleme kuralları, garanti ön onayı gerekip gerekmediği. Spring'i bilmez, birim testle denenir.
- `application/`[`WorkOrderService.java`](../modules/service/src/main/java/com/motobayi/service/application/WorkOrderService.java): yükle → domain metodunu çağır → kaydet → olay yayınla.
- `adapter/out/persistence/`: `WorkOrderEntity` (JPA) domain nesnesine çevrilir.

**Kuralı kim koruyor?** [`ArchitectureTest.java`](../app/src/test/java/com/motobayi/ArchitectureTest.java) (ArchUnit) derlenmiş sınıfları tarar:

| Kural | Anlamı |
|---|---|
| `domainIsFrameworkFree` | domain paketi Spring, JPA, Hibernate ve Jackson'a (`com.fasterxml.jackson`, `tools.jackson`) bağımlı olamaz |
| `domainDoesNotDependOnOuterLayers` | domain, application/adapter'ı bilemez |
| `applicationDoesNotDependOnAdapters` | servis, somut adaptörü değil portu bilir |
| `sharedKernelDependsOnNoBusinessModule` | ortak çekirdek hiçbir iş modülüne bağlı olamaz |
| `platformDependsOnNoBusinessModule` | mesajlaşma altyapısı iş modüllerini tanımaz |
| `modulesTalkOnlyThroughPublicApi` | bir modül diğerine yalnızca `com.motobayi.<modül>.api` paketinden erişebilir |
| `modulesAreFreeOfCycles` | modüller arasında döngüsel bağımlılık olamaz |

Biri kuralı bozarsa `./mvnw verify` kırmızı olur: mimari belge değil, test.

---

## 5. Web katmanı

```mermaid
sequenceDiagram
    participant B as Tarayıcı
    participant C as Controller
    participant V as Bean Validation
    participant S as Service
    participant H as GlobalExceptionHandler
    B->>C: POST /api/v1/accounting/invoices (JSON)
    C->>V: @Valid CreateInvoiceRequest
    alt geçersiz
        V-->>H: MethodArgumentNotValidException
        H-->>B: 400 application/problem+json (alan hataları)
    else iş kuralı ihlali
        C->>S: fatura oluştur
        S-->>H: DomainException("invoice.invalid-term")
        H-->>B: 422 problem+json {code, title, detail}
    else geçerli
        C->>S: fatura oluştur
        S-->>C: fatura
        C-->>B: 201 + gövde
    end
```

| Nerede | Ne yapıyor |
|---|---|
| `*/adapter/in/web/*Controller*.java` | `@RestController`; metotlarda `@PreAuthorize` (yalnızca `ReportController`'da sınıf düzeyinde) |
| `*/adapter/in/web/Dtos.java` | İstek record'ları + `@NotBlank`, `@Size`, `@Valid List<...>` |
| [`GlobalExceptionHandler.java`](../app/src/main/java/com/motobayi/bootstrap/web/GlobalExceptionHandler.java) | `@RestControllerAdvice`: `DomainException` (iş kuralı) → 422, `NotFoundException` → 404, `ForbiddenException` → 403, iyimser kilit çakışması → 409, doğrulama → 400; hepsi RFC 9457 `ProblemDetail` |
| [`shared/domain/DomainException.java`](../platform/shared-kernel/src/main/java/com/motobayi/shared/domain/DomainException.java) | Makinenin okuyacağı `code` (`invoice.not-draft`) + insanın okuyacağı mesaj |

Frontend bütün hataları tek tipten okur ([`http.ts`](../frontend/src/shared/api/http.ts) `ApiError`): kullanıcıya `detail` metnini,
form alanlarına `errors` listesini gösterir, davranışa HTTP durum koduna göre karar verir (ör. 409'da kaydı yeniden yükler).
`code` sözleşmede hazır durur; testler ve başka istemciler metne bağlanmadan hatayı ayırt edebilir.

---

## 6. Güvenlik

```mermaid
sequenceDiagram
    participant B as Tarayıcı
    participant KC as Keycloak
    participant F as Security filtre zinciri
    participant RL as ApiRateLimitFilter
    participant R as Redis (principals cache)
    participant C as Controller
    B->>KC: giriş (OIDC authorization code + PKCE)
    KC-->>B: access token (JWT)
    B->>F: GET /api/v1/... Authorization: Bearer
    F->>F: imza (JWKS), süre ve yayıncı (iss)
    F->>R: JwtUserAuthenticationConverter → PrincipalService.load(userId)
    R-->>F: CurrentUser (kurum, rol, sayfa yetkileri)
    F->>RL: kullanıcı başına sınır (100/sn)
    alt sınır aşıldı
        RL-->>B: 429 + Retry-After
    else
        RL->>C: @PreAuthorize("hasAuthority('ACCOUNTING_INVOICES:VIEW')")
        C-->>B: 200 + güvenlik başlıkları (CSP, X-Frame-Options...)
    end
```

| Nerede | Ne yapıyor |
|---|---|
| [`SecurityConfig.java`](../modules/identity/src/main/java/com/motobayi/identity/adapter/in/security/SecurityConfig.java) | Durumsuz (stateless) API, `oauth2ResourceServer().jwt()`, güvenlik başlıkları, istek sınırı filtresi. CORS ayarı yok: yerelde Vite `/api` isteklerini backend'e aktarır (aynı kaynak) |
| [`JwtUserAuthenticationConverter.java`](../modules/identity/src/main/java/com/motobayi/identity/adapter/in/security/JwtUserAuthenticationConverter.java) | JWT'deki kullanıcıyı veritabanındaki kullanıcıya çevirir; yetkiler `SAYFA:SEVİYE` biçiminde |
| [`PrincipalService.java`](../modules/identity/src/main/java/com/motobayi/identity/application/PrincipalService.java) | Kullanıcı + kurum + yetki; Redis'te 10 dk saklanır |
| `@PreAuthorize` | Controller'larda sayfa yetkisi (`VIEW` < `EDIT` < `APPROVE`) |
| `*Scope` sınıfları (`CatalogScope`, `InventoryScope`, `ServiceScope`, `WarrantyScope`, `AccountingScope`, `ReportScope`) | Kiracı izolasyonu. Kural modüle göre değişir; genel olarak bayi kendi verisini, distribütör bağlı bayilerini, platform hepsini görür |
| [`ApiRateLimitFilter.java`](../modules/identity/src/main/java/com/motobayi/identity/adapter/in/security/ApiRateLimitFilter.java) | Resilience4j RateLimiter, kullanıcı başına |
| [`ProblemJsonSecurityHandlers.java`](../modules/identity/src/main/java/com/motobayi/identity/adapter/in/security/ProblemJsonSecurityHandlers.java) | 401/403/429'u da Problem Details olarak yazar (bu hatalar MVC'ye ulaşmaz) |
| [`KeycloakIdentityProvider.java`](../modules/identity/src/main/java/com/motobayi/identity/adapter/out/keycloak/KeycloakIdentityProvider.java) | `RestClient` ile Keycloak'ta kullanıcı açma, silme, etkinleştirme ve pasifleştirme |

**Neden yetki JWT'de değil?** Rol değişince token süresi dolana kadar eski yetki geçerli kalırdı. Yetkiler veritabanından
okunur, Redis'te saklanır, rol değişince `@CacheEvict` ile silinir ([ADR-0008](adr/0008-kimlik-ve-yetkilendirme.md)).

---

## 7. Kalıcılık: JPA ve JDBC

Projede iki erişim yolu bilerek birlikte kullanılıyor:

```mermaid
flowchart LR
    subgraph JPA["Spring Data JPA (Hibernate)"]
        I["identity<br/>kullanıcı, rol, kurum"]
        CA["catalog<br/>model, parça, işçilik"]
        SE["service<br/>iş emri, satır, araç"]
        WA["warranty<br/>başvuru, satır, olay"]
    end
    subgraph JDBC["JdbcClient / NamedParameterJdbcTemplate"]
        IN["inventory<br/>stok kilidi, FIFO lot"]
        AC["accounting<br/>defter, fatura, tahsilat"]
        RE["reporting<br/>materialized view"]
        MS["messaging<br/>outbox, skip locked"]
    end
    JPA --> PG[("PostgreSQL")]
    JDBC --> PG
```

| Ne zaman hangisi | Neden |
|---|---|
| **JPA**: ilişkili, nesne gibi davranan kayıtlar | Bir iş emri satırlarıyla birlikte yüklenir, değişir, kaydedilir. `@Version` ile iyimser kilit (iki kişi aynı iş emrini değiştirirse ikincisi 409 alır). |
| **JDBC**: SQL'in kendisinin önemli olduğu yerler | `select ... for update` ile stok satır kilidi, FIFO lot tüketimi, defter bakiyesi, `refresh materialized view`, `for update skip locked`. ORM bunları ya gizler ya zorlaştırır. |

Örnekler:
- [`JdbcStockStore.lock(keys)`](../modules/inventory/src/main/java/com/motobayi/inventory/adapter/out/persistence/JdbcStockStore.java): aynı parçayı aynı anda iki iş emri düşmeye çalışırsa biri bekler; negatif stok oluşmaz ([ADR-0010](adr/0010-stok-modeli.md)).
- [`Fifo.consume(lots, quantity)`](../modules/inventory/src/main/java/com/motobayi/inventory/domain/Fifo.java): saf Java; en eski lottan başlayarak maliyet katmanları döner.
- [`JdbcReportQueries`](../modules/reporting/src/main/java/com/motobayi/reporting/adapter/out/persistence/JdbcReportQueries.java): kapsam (`ReportScope`) koşulunu SQL'e ekler.
- `*Entity.java`'larda `@Version Long version`: istemci de gördüğü sürümü geri gönderir (ör. iş emrinde `ActionRequest.version`); eskiyse 409 döner.

---

## 8. Flyway

Şema kodla birlikte sürümlenir; uygulama açılırken eksik migration'lar sırayla uygulanır.

```mermaid
flowchart LR
    subgraph Classpath["classpath:db/migration/*"]
        direction LR
        P["platform V0001–V0003<br/>outbox, processed_event"]
        I["identity V01xx"]
        C["catalog V02xx"]
        N["inventory V03xx"]
        S["service V04xx"]
        W["warranty V05xx"]
        A["accounting V06xx"]
        R["reporting V07xx<br/>materialized view"]
    end
    subgraph Seed["classpath:db/seed/* (dev ve test)"]
        X["V9xxx sentetik veri"]
    end
    Classpath --> FW["Flyway<br/>(açılışta)"]
    Seed --> FW
    FW --> PG[("flyway_schema_history")]
```

- Her modül kendi numara aralığını kullanır: çakışma olmaz, modülün tabloları kendi klasöründe durur.
- Uygulanmış bir migration **asla değiştirilmez**; düzeltme yeni bir migration'dır.
- Sentetik veri (`V9xxx`) `dev` ve `test` profillerinde yüklenir; varsayılan ayarda (üretim) yüklenmez.
- Örnek: [`V0700__report_read_models.sql`](../modules/reporting/src/main/resources/db/migration/reporting/V0700__report_read_models.sql), [`V0402__search_indexes.sql`](../modules/service/src/main/resources/db/migration/service/V0402__search_indexes.sql) (trigram indeks).

---

## 9. Redis cache

```mermaid
sequenceDiagram
    participant F as JWT converter
    participant P as PrincipalService
    participant R as Redis
    participant DB as PostgreSQL
    F->>P: load(userId)
    P->>R: GET motobayi::principals::{userId}
    alt cache'te var (çoğu istek)
        R-->>P: CurrentUser
    else yok
        P->>DB: kullanıcı + kurum + bağlı kurumlar + rol yetkileri
        P->>R: SET (10 dk)
    end
    Note over P,R: Rol/yetki değişince @CacheEvict → bir sonraki istek taze okur
```

| Nerede | Ne yapıyor |
|---|---|
| [`PrincipalService.java`](../modules/identity/src/main/java/com/motobayi/identity/application/PrincipalService.java) | `@Cacheable(cacheNames = CACHE, key = "#userId", unless = "#result == null")`; `CACHE = "principals"` |
| [`CacheConfig.java`](../app/src/main/java/com/motobayi/bootstrap/cache/CacheConfig.java) | 10 dk TTL, `motobayi::` öneki, `transactionAware` (temizleme commit'ten sonra uygulanır); açılışta `principals` temizlenir, çünkü yeni migration'lar yetkileri değiştirmiş olabilir |

Ölçüm: `/me` ucu (uygulama açılışında menü ve yetkiler için çağrılır) saniyede ~870 istek, p95 36 ms ([aşama 8](asamalar/8-performans-ve-saglamlastirma.md)).

---

## 10. Kafka ve outbox

**Sorun:** "Veritabanına yaz, sonra Kafka'ya gönder" iki ayrı sistem. Arada uygulama çökerse ya olay kaybolur ya da
veritabanı geri alınmışken olay gitmiş olur.
**Çözüm:** Olay, iş verisiyle **aynı transaction'da** `outbox_event` tablosuna yazılır. Ayrı bir döngü (relay) yayınlanmamış
satırları okuyup Kafka'ya gönderir. Tüketici tarafında `processed_event` tablosu aynı olayın iki kez işlenmesini engeller.

```mermaid
sequenceDiagram
    autonumber
    participant WS as WorkOrderService
    participant DB as PostgreSQL
    participant RL as OutboxRelay (@Scheduled 1 sn)
    participant K as Kafka
    participant L as WorkOrderCompletedListener (warranty)
    participant A as InvoiceDraftListeners (accounting)
    WS->>DB: tek transaction: iş emri = COMPLETED + INSERT outbox_event
    RL->>DB: SELECT ... WHERE published_at IS NULL FOR UPDATE SKIP LOCKED
    RL->>K: send(motobayi.service.work-order-completed, key = iş emri id)
    RL->>DB: published_at = now()
    K-->>L: @KafkaListener
    L->>DB: tek transaction: INSERT processed_event (varsa atla) + garanti başvurusu
    K-->>A: @KafkaListener (ayrı consumer group)
    A->>DB: tek transaction: INSERT processed_event + fatura taslağı
    Note over K,L: denemeler başarısızsa → ...work-order-completed-dlt
```

| Nerede | Ne yapıyor |
|---|---|
| [`Outbox.java`](../platform/messaging/src/main/java/com/motobayi/platform/messaging/Outbox.java) / [`JdbcOutbox.java`](../platform/messaging/src/main/java/com/motobayi/platform/messaging/JdbcOutbox.java) | `publish(topic, key, eventType, payload)`: çağıranın transaction'ına katılır |
| `Outbox*EventPublisher.java` (service, warranty, inventory, accounting) | Modülün olay portunu outbox'a yazarak uygular |
| [`OutboxRelay.java`](../platform/messaging/src/main/java/com/motobayi/platform/messaging/OutboxRelay.java) | `for update skip locked`: birden çok kopya çalışsa da bir satırı aynı anda tek kopya alır. Teslim "en az bir kez"dir: gönderip işaretleyemeden çökerse olay yeniden gider, tekrarı tüketici ayıklar |
| [`ProcessedEvents.java`](../platform/messaging/src/main/java/com/motobayi/platform/messaging/ProcessedEvents.java) | Tüketicide idempotency (`firstTime(...)`): `processed_event` tablosunda `(consumer, event_id)` birincil anahtar |
| [`MessagingConfig.java`](../platform/messaging/src/main/java/com/motobayi/platform/messaging/MessagingConfig.java) | `DefaultErrorHandler` + `ExponentialBackOff` + `DeadLetterPublishingRecoverer` (`-dlt`) |
| [`MessagingRetention.java`](../platform/messaging/src/main/java/com/motobayi/platform/messaging/MessagingRetention.java) | Yayınlanmış outbox 7 gün, işlenmiş olay 30 gün sonra parça parça silinir |
| Jackson 3 (`tools.jackson.databind.json.JsonMapper`) | Olay gövdesinin JSON'a çevrilmesi |

Olay akışının tamamı:

```mermaid
flowchart LR
    SRV["service<br/>iş emri tamamlandı"] -->|"motobayi.service.work-order-completed"| WAR["warranty<br/>başvuru taslağı"]
    SRV -->|"motobayi.service.work-order-completed"| ACC["accounting<br/>satış faturası taslağı"]
    WAR -->|"motobayi.warranty.claim-decided"| ACC
    INV["inventory<br/>transfer teslim"] -->|"motobayi.inventory.transfer-received"| ACC
    ACC -->|"motobayi.accounting.invoice-issued"| EXP["accounting<br/>dış muhasebe aktarımı<br/>(ExportListener)"]
```

---

## 11. Resilience4j

### 11.1 Dış muhasebe sistemine aktarım
Dış sistem yavaşlayabilir, hata verebilir ya da tamamen düşebilir. Üç katman sırayla sarılır:

```mermaid
flowchart LR
    CALL["export(fatura)"] --> RT["Retry<br/>3 deneme, 0,5 sn → 1 sn"]
    RT --> CB["CircuitBreaker<br/>son 10 çağrının %50'si hata → 30 sn açık"]
    CB --> TL["TimeLimiter<br/>3 sn"]
    TL --> VT["sanal thread"] --> EXT["Dış sistem<br/>(simülatör)"]
    CB -. "açıksa hemen" .-> FAIL["CallNotPermitted<br/>→ durum: FAILED, ekrandan tekrar"]
```

```java
// ResilientAccountingExport.java
Callable<String> limited = TimeLimiter.decorateFutureSupplier(timeLimiter,
        () -> CompletableFuture.supplyAsync(() -> system.receive(invoice), executor));   // sanal thread
Callable<String> guarded = CircuitBreaker.decorateCallable(circuitBreaker, limited);
Callable<String> retried = Retry.decorateCallable(retry, guarded);
```
**Neden bu sıra?** Her deneme ayrı süre sınırına tabi (TimeLimiter içte); devre açıksa Retry boşuna beklemez,
hızlıca vazgeçer (`ignore-exceptions: CallNotPermittedException`). Kalıcı başarısızlıklar `accounting_export` tablosunda durur ve ekrandan yeniden denenir
([ADR-0006](adr/0006-muhasebe-entegrasyonu.md)).

### 11.2 Kullanıcı başına istek sınırı
[`ApiRateLimitFilter`](../modules/identity/src/main/java/com/motobayi/identity/adapter/in/security/ApiRateLimitFilter.java)
her kullanıcıya bir `RateLimiter` verir (saniyede 100 izin, beklemeden ret). Ölçüm: 1 saniyede 1000 istek → 100 geçti, 900'ü 429.

---

## 12. S3 ile dosya

```mermaid
sequenceDiagram
    participant B as Tarayıcı
    participant API as PhotoService
    participant S3 as S3 / SeaweedFS
    B->>API: POST fotoğraf (multipart)
    API->>API: ilk baytlardan tür, boyut ve adet kontrolü
    API->>S3: PutObject (anahtar: work-orders/{iş emri}/{uuid}.{uzantı})
    B->>API: GET fotoğraflar
    API-->>B: 10 dk geçerli imzalı adresler (S3Presigner)
    B->>S3: GET imzalı adres (doğrudan)
```

[`S3PhotoStorage.java`](../modules/service/src/main/java/com/motobayi/service/adapter/out/storage/S3PhotoStorage.java): AWS SDK v2 `S3Client` + `S3Presigner`.
Yükleme uygulamadan geçer (içerik denetlenir), indirme doğrudan depodan yapılır; yetki kontrolü imzalı adres üretilirken yapılır
([ADR-0012](adr/0012-on-onay-fotograf-servis-gecmisi.md)). Aynı kod gerçek AWS S3'te de çalışır.

---

## 13. Zamanlanmış işler

| Sınıf | Sıklık | İş |
|---|---|---|
| [`OutboxRelay`](../platform/messaging/src/main/java/com/motobayi/platform/messaging/OutboxRelay.java) | 1 sn | Yayınlanmamış olayları Kafka'ya gönder |
| [`MessagingRetention`](../platform/messaging/src/main/java/com/motobayi/platform/messaging/MessagingRetention.java) | 1 saat | Eski outbox ve processed_event satırlarını sil |
| [`ReportRefreshScheduler`](../modules/reporting/src/main/java/com/motobayi/reporting/adapter/in/scheduling/ReportRefreshScheduler.java) | 5 dk + açılışta | `refresh materialized view concurrently`; `pg_try_advisory_xact_lock` ile tek kopya yeniler |

Birden çok uygulama kopyası çalıştığında outbox aktarımı `skip locked`, rapor yenileme advisory lock ile çakışmaz.
Temizlik işinde kilit yok: iki kopya aynı anda çalışsa da yalnızca zaten silinecek satırları siler. Ayrı bir dağıtık
zamanlayıcıya gerek kalmaz.

---

## 14. Gözlemlenebilirlik

```mermaid
flowchart LR
    APP["Spring Boot<br/>Micrometer Observation"] -->|"OTLP iz"| OT["OpenTelemetry Collector"]
    APP -->|"OTLP metrik (15 sn)"| OT
    OT --> TEMPO["Tempo (iz)"]
    OT --> MIM["Prometheus (metrik)"]
    TEMPO & MIM --> G["Grafana"]
    APP -.->|"log satırında traceId/spanId"| CON["konsol<br/>(sunucuda JSON/ECS)"]
```

- `spring-boot-starter-opentelemetry` + `application.yml` `management.tracing`, `management.opentelemetry.tracing.export.otlp`, `management.otlp.metrics.export`.
- Gelen HTTP istekleri ve `RestClient` ile yapılan dış çağrılar Micrometer Observation üzerinden otomatik iz (span) üretir.
  **Sınır:** Kafka ve JDBC için izleme açılmadı. İz HTTP isteğinde biter, olayın tüketicisine taşınmaz.
- Her log satırı `[motobayi,traceId,spanId]` taşır (`logging.pattern.correlation`); izdeki kimlikle loglarda arama yapılır.
  Sunucuda `LOG_FORMAT=ecs` ile loglar JSON olur. Loglar konsola yazılır, Loki'ye gönderilmez.
- `/actuator/prometheus` ucu da açık, ama yerel kurulumda onu okuyan yok: metrikler OTLP ile gider.
- Resilience4j durum ve sayaçları (devre açık/kapalı, deneme sayısı) `resilience4j-micrometer` ile metrik olarak çıkar.
- Grafana LGTM yerelde tek konteyner (Collector + Prometheus + Tempo + Loki + Grafana), `compose.yaml` içinde.
- `/actuator/health/liveness` ve `/readiness`: konteyner ya da Kubernetes sağlık kontrolü için hazır uçlar ([ADR-0005](adr/0005-gozlemlenebilirlik.md)).

---

## 15. OpenAPI

[`OpenApiConfig.java`](../app/src/main/java/com/motobayi/bootstrap/openapi/OpenApiConfig.java) + springdoc:
controller'lardan otomatik API belgesi. `http://localhost:18080/swagger-ui.html` adresinde "Authorize" düğmesine
bir access token yapıştırıp uçları denemek mümkün (`@SecurityScheme(bearer, JWT)`). Belge koddan üretildiği için koddan geri kalmaz.

---

## 16. Test

```mermaid
flowchart TB
    subgraph Birim["Birim testleri (Surefire, 96)"]
        U1["domain: WorkOrder, Fifo, Money,<br/>WarrantyClaim, Invoice"]
        U2["application: sahte port ile servis<br/>(ReportServiceTest, FakeQueries)"]
        U3["filtre: ApiRateLimitFilterTest"]
    end
    subgraph Mimari["Mimari (ArchUnit, 7)"]
        A1["ArchitectureTest"]
    end
    subgraph Entegrasyon["Entegrasyon (Failsafe, 106)"]
        I1["@SpringBootTest + gerçek HTTP"]
        I2["Testcontainers:<br/>PostgreSQL, Kafka, Redis, S3"]
        I3["ApplicationIT, IdentityIT, CatalogIT,<br/>InventoryIT, WorkOrderIT, ApprovalAndPhotoIT,<br/>WarrantyClaimIT, AccountingIT, AccountingExportIT,<br/>ReportingIT, SecurityHardeningIT,<br/>MessagingRetentionIT, ListenerThreadIT"]
    end
    Birim --> Mimari --> Entegrasyon
```

| Nerede | Ne yapıyor |
|---|---|
| `modules/*/src/test`, `platform/shared-kernel/src/test` | JUnit 6 (Jupiter) + AssertJ birim testleri; Spring açılmaz, milisaniyeler sürer |
| [`InfrastructureContainers.java`](../app/src/test/java/com/motobayi/support/InfrastructureContainers.java) | Testcontainers: gerçek PostgreSQL 17, Kafka, Redis, S3 (SeaweedFS). İlk üçünün bağlantısını `@ServiceConnection` kurar; S3 adresi `DynamicPropertyRegistrar` ile elle verilir |
| [`IntegrationTest.java`](../app/src/test/java/com/motobayi/support/IntegrationTest.java) | Ortak açıklama (annotation): bütün IT sınıfları aynı ayarı kullandığı için Spring context'i ve konteynerler bir kez açılıp paylaşılır |
| [`TestSecurityConfig.java`](../app/src/test/java/com/motobayi/support/TestSecurityConfig.java), [`SeedUsers.java`](../app/src/test/java/com/motobayi/support/SeedUsers.java) | Keycloak yerine testin kendi anahtarıyla imzaladığı JWT (imza gerçekten doğrulanır); bayi/distribütör/platform kullanıcıları |
| [`ArchitectureTest.java`](../app/src/test/java/com/motobayi/ArchitectureTest.java) | Bölüm 4'teki kurallar |

**Neden H2 değil, gerçek PostgreSQL?** `for update skip locked`, materialized view, `pg_trgm`, advisory lock gibi
PostgreSQL'e özgü davranışlar ancak gerçeğiyle denenebilir. Toplam: **209 test** ([aşama 8](asamalar/8-performans-ve-saglamlastirma.md)).

---

## 17. Bir isteğin yolculuğu

İş emri ekranında "Tamamla" düğmesine basıldığında hangi teknoloji ne zaman devreye giriyor:

```mermaid
sequenceDiagram
    autonumber
    participant UI as React
    participant SEC as Security + RateLimit
    participant C as WorkOrderController
    participant S as WorkOrderService
    participant D as WorkOrder (domain)
    participant INV as inventory.api (StockReservations)
    participant DB as PostgreSQL
    participant O as Outbox
    participant K as Kafka
    UI->>SEC: POST /api/v1/service/work-orders/{id}/actions/complete (JWT)
    SEC->>SEC: JWT doğrula, Redis'ten yetki, 429 kontrolü
    SEC->>C: @PreAuthorize SERVICE_WORK_ORDERS:EDIT
    C->>S: act(id, version, COMPLETE) [sanal thread]
    S->>DB: iş emrini yükle (JPA, @Version)
    S->>D: complete(): durum geçişi kuralları
    S->>INV: consume(rezervasyon) → stok kilidi, FIFO maliyet (JDBC)
    S->>O: publish(work-order-completed)
    S->>DB: COMMIT (iş emri + stok + outbox tek transaction)
    C-->>UI: 200 (iz kimliği log'da)
    O--)K: OutboxRelay (1 sn içinde)
    K--)DB: warranty: başvuru taslağı · accounting: fatura taslağı
```

---

## 18. Özet tablo

| Teknoloji | Sürüm | Ana dosya(lar) | Tek cümleyle |
|---|---|---|---|
| Java | 21 | `application.yml` (`threads.virtual`), record'lar, switch | Sanal thread ile bekleyen istek ucuz; record ile az kod |
| Spring Boot | 4.2 | `app/`, her modülün `pom.xml`'i | Tek süreç, modüler yapı, starter'larla altyapı |
| Spring Web MVC + Validation | 7.1 | `*Controller`, `Dtos.java`, `GlobalExceptionHandler` | REST, girdi doğrulama, Problem Details hataları |
| Spring Security + OAuth2 | 7.2 | `SecurityConfig`, `JwtUserAuthenticationConverter` | Keycloak JWT, sayfa yetkisi, kiracı izolasyonu |
| Spring Data JPA / Hibernate | 4.2 / 7.4 | `*Entity`, `SpringDataRepositories`, `ServiceRepositories` | İlişkili kayıtlar, iyimser kilit |
| Spring JDBC (`JdbcClient`) | 7.1 | `Jdbc*Repository`, `JdbcStockStore`, `JdbcReportQueries` | Kilit, FIFO, defter, rapor SQL'i |
| Flyway | 12 | `db/migration/<modül>/V*.sql` | Şema kodla birlikte sürümlenir |
| PostgreSQL | 17 | migration'lar | Materialized view, trigram, skip locked, advisory lock |
| Redis + Spring Cache | 7.4 (sunucu) | `PrincipalService`, `CacheConfig` | Oturum yetkilerini her istekte DB'den okumamak |
| Spring Kafka | 4.2 | `OutboxRelay`, `*Listener`, `MessagingConfig` | Modüller arası olaylar, DLT |
| Jackson | 3.1 | `JsonMapper` | JSON (API ve olaylar) |
| Resilience4j | 2.4 | `ResilientAccountingExport`, `ApiRateLimitFilter` | Retry, CircuitBreaker, TimeLimiter, RateLimiter |
| AWS SDK v2 (S3) | 2 | `S3PhotoStorage` | Fotoğraf, imzalı kısa süreli adres |
| Micrometer + OpenTelemetry | – | `application.yml` | HTTP istekleri için iz, uygulama metrikleri |
| springdoc OpenAPI | 3.3 | `OpenApiConfig` | Koddan API belgesi |
| JUnit (Jupiter), AssertJ | 6.1 / 3.27 | `*Test`, `*IT` | Birim ve entegrasyon testi |
| Testcontainers | 2 | `InfrastructureContainers` | Gerçek PostgreSQL, Kafka, Redis, S3 ile test |
| ArchUnit | 1.4 | `ArchitectureTest` | Mimari kurallar test olarak |
| Maven (wrapper) | 3.9 | kök `pom.xml` | Çok modüllü derleme, Surefire/Failsafe |
