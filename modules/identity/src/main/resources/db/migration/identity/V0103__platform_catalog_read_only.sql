-- Katalog distribütörün ticari verisidir: platform yöneticisi görür ama değiştirmez.
-- Sayfa yetkisi bu kuralla uyumlu olsun diye platform yöneticisinin katalog yetkilerini VIEW'a indiriyoruz
-- (backend'deki CatalogScope zaten reddediyordu; bu, ekranda gereksiz "Düzenle" düğmesi görünmesini önler).
-- V0101 değiştirilmez: uygulanmış migration'a dokunmak Flyway checksum kontrolünü bozar.
update role_page_permission
set level = 'VIEW'
where role_id = 'b0000000-0000-4000-8000-000000000001'
  and page_code like 'CATALOG\_%';
