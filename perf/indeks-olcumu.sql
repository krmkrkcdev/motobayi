-- Aşama 8: indekslerin etkisini ölçer. Her şey tek transaction'da ve sonunda ROLLBACK: veritabanı değişmez.
-- Çalıştırma: docker exec -i motobayi-postgres-1 psql -U motobayi -d motobayi < perf/indeks-olcumu.sql
-- Not: V0402 uygulanmış bir veritabanında ilgili indeksler önce transaction içinde düşürülür, sonra yeniden kurulur.
\timing off
begin;
set local client_min_messages = warning;
drop index if exists ix_work_order_number_trgm;
drop index if exists ix_work_order_open;

-- 200 bin sentetik iş emri (mevcut seed satırlarının kopyası, yeni numara ve tarihle; çoğu kapalı).
insert into work_order (id, number, dealer_id, distributor_id, vehicle_id, customer_id, warehouse_id, km, complaint, status,
                        created_at, created_by, closed_at, updated_at)
select gen_random_uuid(), 'IE-P-' || lpad(g::text, 7, '0'), w.dealer_id, w.distributor_id, w.vehicle_id, w.customer_id,
       w.warehouse_id, w.km, w.complaint,
       case when g % 50 = 0 then 'IN_PROGRESS' else 'DELIVERED' end,
       now() - make_interval(days => (g % 900)), w.created_by,
       case when g % 50 = 0 then null else now() - make_interval(days => (g % 900)) + interval '1 day' end, now()
from generate_series(1, 200000) g
join lateral (select * from work_order where number like 'IE-%-9_____' order by number offset (g % 200) limit 1) w on true;
analyze work_order;

\echo '--- 1) Numarada "içinde geçen" arama, indekssiz'
explain (analyze, costs off, timing on, summary on) select count(*) from work_order where number like '%0123456%';
create index ix_work_order_number_trgm on work_order using gin (number gin_trgm_ops);
analyze work_order;
\echo '--- 1) Aynı arama, trigram indeksiyle'
explain (analyze, costs off, timing on, summary on) select count(*) from work_order where number like '%0123456%';

\echo '--- 2) Bir bayinin açık iş emirleri, kısmi indekssiz'
explain (analyze, costs off, timing on, summary on)
select status, count(*) from work_order
where dealer_id = 'c0000000-0000-4000-8000-000000000101' and status not in ('COMPLETED', 'DELIVERED', 'CANCELLED') group by status;
create index ix_work_order_open on work_order (dealer_id, created_at) where status not in ('COMPLETED', 'DELIVERED', 'CANCELLED');
analyze work_order;
\echo '--- 2) Aynı sorgu, kısmi indeksle'
explain (analyze, costs off, timing on, summary on)
select status, count(*) from work_order
where dealer_id = 'c0000000-0000-4000-8000-000000000101' and status not in ('COMPLETED', 'DELIVERED', 'CANCELLED') group by status;
select pg_size_pretty(pg_relation_size('ix_work_order_open')) as kismi_indeks,
       pg_size_pretty(pg_relation_size('ix_work_order_dealer')) as tam_indeks;
rollback;
