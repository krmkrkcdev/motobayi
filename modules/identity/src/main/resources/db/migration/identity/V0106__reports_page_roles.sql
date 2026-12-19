-- Aşama 7: raporlar. REPORTS sayfası V0100'den beri var; yöneticiler, garanti uzmanı ve muhasebe zaten VIEW yetkili.
-- Servis danışmanı (açık iş emirleri) ve depo sorumlusu (kritik stok) da görsün; her zaman yalnızca kendi bayisinin verisi.
insert into role_page_permission (role_id, page_code, level)
select r.id, 'REPORTS', 'VIEW' from role r
where r.code in ('SERVICE_ADVISOR', 'WAREHOUSE')
  and not exists (select 1 from role_page_permission x where x.role_id = r.id and x.page_code = 'REPORTS');
