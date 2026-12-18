# ADR-0004: Java 17 ve Spring Boot 3.5

- **Durum:** Yerini aldı → [ADR-0007](0007-java21-spring-boot-4.md)
- **Tarih:** 2026-12-18

## Bağlam
Hedef iş ilanları Java 17 + Spring Boot 3 bekliyor; orijinal sistem de Java 17 kullanıyordu.
Aralık 2026 itibarıyla Spring Boot 4.x yayında ve Spring Boot 3.5'in açık kaynak desteği
2026 ortasında sona erdi (ticari destek devam ediyor).

## Karar
**Java 17 + Spring Boot 3.5.x** (en güncel yama sürümü) kullanıyoruz.

## Sonuçlar
- ➕ İlanlardaki yığınla birebir uyum; Spring Boot 3 ekosistemi (springdoc, Resilience4j,
  Testcontainers) olgun.
- ➖ Java 21 sanal thread'leri (virtual threads) kullanılamıyor.
- ➖ Uzun vadede Spring Boot 4 / Java 21'e geçiş gerekecek. Geçiş yolu: önce Java 21'e çıkmak,
  sonra Boot 4 geçiş rehberiyle (Jakarta EE 11, Jackson 3) yükseltmek. Hexagonal yapı sayesinde
  domain kodu bu geçişten etkilenmez.
