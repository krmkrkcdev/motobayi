# ADR-0003: Hexagonal mimari ve ArchUnit ile korunan modül sınırları

- **Durum:** Kabul edildi
- **Tarih:** 2026-12-18

## Bağlam
Modüler monolitin değeri, sınırların zamanla aşınmamasına bağlıdır. Kod incelemesi tek başına
yeterli değildir; kuralların otomatik olarak kontrol edilmesi gerekir.

## Karar
Her iş modülünün içi üç katmandır:

```
adapter (web, persistence, messaging)  →  application (use case, port)  →  domain
```

- `domain`: saf Java. Spring, JPA, Jackson bağımlılığı **yasak**. İş kuralları burada.
- `application`: use case'ler ve port arayüzleri (ör. `StockRepository`). Adapter'lara bağımlı olamaz.
- `adapter`: REST controller, JPA entity/repository, Kafka producer/consumer.

Kurallar `app/src/test/java/com/motobayi/ArchitectureTest.java` içinde ArchUnit testleridir.
İhlal derlemeyi (CI'ı) kırar. Ayrıca modüller arasında döngüsel bağımlılık yasaktır.

**Migration numaralandırma:** Her modül kendi Flyway sürüm aralığını kullanır
(V0100 identity, V0200 catalog, V0300 inventory, ...). Böylece modüller birbirinin migration
sırasını bozmaz.

## Sonuçlar
- ➕ Domain kuralları veritabanı ve Spring olmadan milisaniyelerde birim testiyle doğrulanır.
- ➕ JPA entity'si ile domain modeli ayrıldığı için veritabanı şeması domain'i kirletmez.
- ➖ Domain ↔ JPA entity eşleme kodu yazılır (biraz tekrar). Bunu, iş kuralı yoğun modüllerde
  (stok, iş emri, garanti) kabul ediyoruz; basit CRUD alanlarında (katalog tanımları) pragmatik
  olarak daha ince bir yapı kullanılabilir ve bu ilgili modülde not edilir.
