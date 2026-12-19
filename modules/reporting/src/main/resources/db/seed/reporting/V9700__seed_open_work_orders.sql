-- SENTETİK açık iş emirleri (yalnızca dev/test): raporların "açık iş emirleri" sekmesi boş kalmasın.
-- Geçmiş seed iş emirlerinin araç/müşteri/depo bilgisinden türetilir; yaşları migration anına göredir (0-20 gün),
-- böylece veritabanı eskidikçe iş emirleri de "eskir". Numaralar 'IE-<yıl>-97nnnn': uygulamanın sırasıyla çakışmaz.
-- Parça satırı yok (rezervasyon gerektirirdi); müşteri onayından sonraki durumlara kaynağın işçilik satırları kopyalanır.

create temporary table seed_open_wo on commit drop as
select md5('seed-open-wo-' || n)::uuid as id,
       'IE-' || extract(year from now())::int || '-97' || lpad(n::text, 4, '0') as number,
       src.id as source_id, src.dealer_id, src.distributor_id, src.vehicle_id, src.customer_id, src.warehouse_id,
       src.km + 500 + (n * 37) % 3000 as km, src.complaint, src.created_by,
       (array['RECEIVED', 'RECEIVED', 'DIAGNOSIS', 'DIAGNOSIS', 'AWAITING_CUSTOMER_APPROVAL', 'IN_PROGRESS', 'IN_PROGRESS'])[1 + n % 7] as status,
       now() - make_interval(days => ((n * 7) % 21)::int, hours => ((n * 5) % 9)::int) as created_at
from (select w.*, row_number() over (order by w.number desc) as n
      from work_order w
      where w.number like 'IE-%-9_____' and w.status = 'DELIVERED') src
where src.n <= 48;

insert into work_order (id, number, dealer_id, distributor_id, vehicle_id, customer_id, warehouse_id, km, complaint, diagnosis,
                        status, customer_approved_by, customer_approved_at, created_at, created_by, updated_at)
select id, number, dealer_id, distributor_id, vehicle_id, customer_id, warehouse_id, km, complaint,
       case when status <> 'RECEIVED' then complaint || ': kontrol edildi' end,
       status,
       case when status = 'IN_PROGRESS' then 'Müşteri, telefonla' end,
       case when status = 'IN_PROGRESS' then created_at + interval '3 hours' end,
       created_at, created_by, created_at + interval '1 hour'
from seed_open_wo;

insert into work_order_line (id, work_order_id, position, type, item_id, code, name, quantity, unit_price, vat_rate, payer, part_group_id)
select md5('seed-open-wol-' || o.id || '-' || l.position)::uuid, o.id, l.position, l.type, l.item_id, l.code, l.name, l.quantity,
       l.unit_price, l.vat_rate, 'CUSTOMER', l.part_group_id
from seed_open_wo o
join work_order_line l on l.work_order_id = o.source_id and l.type = 'LABOR'
where o.status in ('AWAITING_CUSTOMER_APPROVAL', 'IN_PROGRESS');
