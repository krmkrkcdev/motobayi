# ADR-0007: Java 21 ve Spring Boot 4

- **Durum:** Kabul edildi (ADR-0004'ün yerini alır)
- **Tarih:** 2026-12-18

## Bağlam
ADR-0004'te ilanlarla birebir uyum için Java 17 + Spring Boot 3.5 seçilmişti. Ancak:
- Spring Boot 3.5'in açık kaynak desteği 2026 ortasında bitti. Yeni başlayan bir projeyi
  desteği bitmiş bir sürümle kurmak, ilk günden teknik borç almak demek.
- Proje henüz iskelet aşamasında. Geçişin en ucuz olduğu an şimdi; iş kodu yazıldıktan sonra
  geçiş maliyeti büyür.

## Karar
**Java 21 (LTS) + Spring Boot 4.2** kullanıyoruz. Bağlı kütüphaneler: Spring Framework 7,
Hibernate 7, Testcontainers 2, springdoc 3, Resilience4j (`resilience4j-spring-boot4`).

## Geçişte değişenler
- Starter'lar teknoloji bazında bölündü: `spring-boot-starter-webmvc`, `spring-boot-starter-flyway`,
  `spring-boot-starter-opentelemetry`.
- Testcontainers 2: artifact adları (`testcontainers-postgresql`) ve paketler değişti.
- Testlerde `TestRestTemplate` yerine Spring Framework 7'nin `RestTestClient`'ı.
- OTLP iz ayarı `management.opentelemetry.tracing.export.otlp.endpoint` altına taşındı.
- Maven Enforcer: Java 21 dışında bir JDK ile derleme, anlaşılır bir mesajla en başta durur.

## Sonuçlar
- ➕ Destek süresi olan, güncel bir yığın.
- ➕ **Sanal thread'ler** (`spring.threads.virtual.enabled=true`): her istek ucuz bir sanal thread'de
  çalışır, DB/Kafka/harici sistem beklerken işletim sistemi thread'i bloke olmaz. Reaktif
  programlamanın karmaşıklığı olmadan yüksek eşzamanlılık sağlar.
- ➕ Java 21 dil özellikleri: `record` pattern'leri, `switch` pattern matching, sealed tipler.
  Durum makinelerinde (iş emri, garanti) daha güvenli kod yazılır.
- ➖ Bazı üçüncü parti kütüphanelerin Boot 4 desteği yeni. Bir uyumsuzluk çıkarsa ilgili
  modülde not edilir.
- ➖ Sanal thread'lerle `synchronized` blok içinde uzun I/O yapmak thread'i "pin"leyebilir;
  kilitleme için `ReentrantLock` tercih edilir. Kafka istemcisinde bu gerçekten kilitlenmeye yol açtı; dinleyiciler
  bu yüzden platform thread'de ([ADR-0017](0017-kafka-dinleyicileri-platform-thread.md)).
