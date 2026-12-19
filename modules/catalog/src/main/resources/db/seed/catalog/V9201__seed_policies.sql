-- SENTETİK: iki distribütör farklı servis politikasıyla çalışır (parametrik yapıyı göstermek için).
-- ANADOLU varsayılanlarda kalır (ön onay yok, fotoğraf isteğe bağlı, işçilik KDV %20).
-- EGE: garanti satırı olan iş emri önce distribütör onayına gider ve onaya göndermeden önce fotoğraf zorunlu.
insert into distributor_policy (distributor_id, pre_approval_required, photo_policy)
values ('c0000000-0000-4000-8000-000000000021', true, 'REQUIRED')
on conflict (distributor_id) do nothing;
