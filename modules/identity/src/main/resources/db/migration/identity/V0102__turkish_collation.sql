-- İsim alanlarında Türkçe alfabe sırası ve büyük/küçük harf kuralları (Ç, Ğ, İ/ı, Ö, Ş, Ü).
-- Varsayılan sıralama "Çankaya"yı "Seyhan"dan sonraya koyuyordu.
-- ICU collation'ı, ORDER BY ve lower() işlemlerinin Türkçe kurallarla çalışmasını sağlar.
--
-- Not: V0100'ü düzenlemek yerine yeni migration yazıyoruz. Uygulanmış bir migration değiştirilirse
-- Flyway checksum uyuşmazlığı verir; üretimde şema geçmişi değiştirilemez, ancak ileriye doğru düzeltilir.
alter table organization alter column name type varchar(200) collate "tr-TR-x-icu";
alter table app_user alter column full_name type varchar(200) collate "tr-TR-x-icu";
alter table role alter column name type varchar(100) collate "tr-TR-x-icu";
