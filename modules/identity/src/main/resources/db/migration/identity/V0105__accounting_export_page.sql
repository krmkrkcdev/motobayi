-- Aşama 6b: dış muhasebe aktarım durumu ekranı. Faturaları kesenler görür ve başarısız aktarımı yeniden dener.
insert into page (code, title, path, module, sort_order, max_level, platform_only) values
    ('ACCOUNTING_EXPORTS', 'Muhasebe Aktarımı', '/accounting/exports', 'accounting', 125, 'EDIT', false);

insert into role_page_permission (role_id, page_code, level) values
    ('b0000000-0000-4000-8000-000000000001', 'ACCOUNTING_EXPORTS', 'EDIT'),   -- platform: simülatör ve devre ayarı
    ('b0000000-0000-4000-8000-000000000002', 'ACCOUNTING_EXPORTS', 'EDIT'),   -- distribütör yöneticisi
    ('b0000000-0000-4000-8000-000000000004', 'ACCOUNTING_EXPORTS', 'EDIT'),   -- bayi sahibi
    ('b0000000-0000-4000-8000-000000000008', 'ACCOUNTING_EXPORTS', 'EDIT');   -- muhasebe
