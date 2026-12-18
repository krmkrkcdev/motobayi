# ADR-0002: Veritabanı olarak PostgreSQL

- **Durum:** Kabul edildi
- **Tarih:** 2026-12-18

## Bağlam
Sistemin ilk sürümü MSSQL kullanıyordu. Geliştirme Apple Silicon (ARM) Mac'te, üretim Ubuntu
sunucuda yapılacak. Çok kiracılı veri izolasyonu kritik bir gereksinim.

## Karar
**PostgreSQL 17** kullanıyoruz.

## Sonuçlar
- ➕ ARM üzerinde yerel imaj var; MSSQL'in resmi imajı ARM'da yalnızca emülasyonla (Rosetta) çalışır.
  Bu, Testcontainers testlerini yavaş ve kararsız yapardı.
- ➕ **Row-Level Security (RLS):** kiracı izolasyonunu uygulama filtresine ek olarak veritabanı
  seviyesinde de zorlayabiliriz (savunma derinliği).
- ➕ `pg_trgm` ile parça adı/kodu içinde arama indekslenebilir.
- ➕ Lisans maliyeti yok.
- ➖ Orijinal sistemle aynı veritabanı değil; JPA kullandığımız için uygulama kodu büyük ölçüde
  veritabanından bağımsız, fark migration SQL'lerinde.
