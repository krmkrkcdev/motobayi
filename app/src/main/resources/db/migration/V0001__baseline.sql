-- Şema sürümleme kuralı (ADR-0003):
--   Her modülün migration'ları kendi numara aralığındadır, böylece modüller çakışmaz:
--   V0001-V0099 platform, V0100 identity, V0200 catalog, V0300 inventory,
--   V0400 service, V0500 warranty, V0600 accounting, V0700 reporting, V0800 integration.

-- pg_trgm: parça adı/kodu üzerinde "içinde geçen" (ILIKE '%fren%') aramalarını indeksle hızlandırmak için.
create extension if not exists pg_trgm;
