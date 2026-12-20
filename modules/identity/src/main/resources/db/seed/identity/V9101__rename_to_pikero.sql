-- Ürünün görünen adı PikeRO oldu. V9100 uygulanmış veritabanlarında değiştirilemez (Flyway sağlama toplamı), bu yüzden ayrı adım.
update organization set name = 'PikeRO Platform' where id = 'c0000000-0000-4000-8000-000000000001' and name = 'MotoBayi Platform';
update app_user set email = replace(email, '@motobayi.local', '@pikero.local') where email like '%@motobayi.local';
