-- SENTETİK geçmiş garanti başvuruları: V9401'deki geçmiş iş emirlerinin garanti satırlarından türetilir.
-- Üretici betik yok; her şey SQL ile ve belirlenimci (deterministic) hesaplanır:
--   * kimlikler md5(...)::uuid ile (her çalıştırmada aynı),
--   * durum, iş emri numarasının hashtext() değerinden (her çalıştırmada aynı dağılım).
-- Numaralar 'GB-<yıl>-9xxxxx' biçiminde: uygulamanın sırasıyla (GB-<yıl>-000001'den başlar) çakışmaz.
-- Dağılım (yaklaşık): %55 onaylandı, %15 kısmen onaylandı, %10 reddedildi, %10 karar bekliyor,
-- %5 ek bilgi istendi, %5 taslak (çoğunun süresi dolmuş: gönderilmemiş eski başvuru örneği).

create temp table seed_claim on commit drop as
select md5('claim:' || w.id)::uuid                                         as id,
       'GB-' || extract(year from w.closed_at)::int || '-9' ||
       lpad((row_number() over (order by w.closed_at, w.number))::text, 5, '0') as number,
       w.id as work_order_id, w.number as work_order_number, w.dealer_id, w.distributor_id, w.vehicle_id,
       v.vin, v.model_id, v.warranty_start, w.km, w.complaint, w.diagnosis, w.closed_at,
       case
           when abs(hashtext(w.number)) % 20 < 11 then 'APPROVED'
           when abs(hashtext(w.number)) % 20 < 14 then 'PARTIALLY_APPROVED'
           when abs(hashtext(w.number)) % 20 < 16 then 'REJECTED'
           when abs(hashtext(w.number)) % 20 < 18 then 'SUBMITTED'
           when abs(hashtext(w.number)) % 20 < 19 then 'INFO_REQUESTED'
           else 'DRAFT'
       end as status,
       dealer.name as dealer_name, distributor.name as distributor_name
from work_order w
         join vehicle v on v.id = w.vehicle_id
         join organization dealer on dealer.id = w.dealer_id
         join organization distributor on distributor.id = w.distributor_id
where w.number like 'IE-%-9%'
  and w.status in ('COMPLETED', 'DELIVERED')
  and w.closed_at is not null
  and exists (select 1 from work_order_line l where l.work_order_id = w.id and l.payer = 'WARRANTY');

insert into warranty_claim (id, number, work_order_id, work_order_number, dealer_id, distributor_id, vehicle_id, vin, model_id,
                            warranty_start, km, complaint, diagnosis, repaired_at, submit_deadline, status, submitted_at,
                            decided_at, created_at, updated_at)
select id, number, work_order_id, work_order_number, dealer_id, distributor_id, vehicle_id, vin, model_id, warranty_start, km,
       complaint, diagnosis, closed_at, (closed_at at time zone 'Europe/Istanbul')::date + 30, status,
       case when status <> 'DRAFT' then closed_at + interval '2 days' end,
       case when status in ('APPROVED', 'PARTIALLY_APPROVED', 'REJECTED') then closed_at + interval '6 days' end,
       closed_at,
       closed_at + case status when 'DRAFT' then interval '0' when 'SUBMITTED' then interval '2 days'
                               when 'INFO_REQUESTED' then interval '4 days' else interval '6 days' end
from seed_claim;

-- Satırlar: iş emrinin garanti satırları. Kapsam, katalogdaki kurala göre hesaplanır (parça grubuna özel kural
-- varsa o, yoksa modelin genel kuralı) — uygulamanın taslak oluştururken yaptığının aynısı.
-- Başvurudaki sırası (1, 2, ...) ile birlikte garanti satırları.
create temp table seed_line on commit drop as
select c.id as claim_id, c.status, c.model_id, c.warranty_start, c.km, c.closed_at, l.*,
       row_number() over (partition by c.id order by l.position) as rn
from seed_claim c
         join work_order_line l on l.work_order_id = c.work_order_id and l.payer = 'WARRANTY';

insert into warranty_claim_line (id, claim_id, position, work_order_line_id, type, code, name, quantity, unit_price, vat_rate,
                                 part_group_id, covered, coverage_reason, coverage_expires_on, coverage_max_km,
                                 decision, approved_net, decision_note)
select md5('claim-line:' || l.id)::uuid, l.claim_id, l.rn, l.id, l.type, l.code, l.name, l.quantity, l.unit_price, l.vat_rate,
       l.part_group_id, cov.covered, cov.reason, cov.expires_on, r.max_km, d.decision, d.approved_net, d.note
from seed_line l
         left join lateral (
    select wr.months, wr.max_km from warranty_rule wr
    where wr.model_id = l.model_id and (wr.part_group_id = l.part_group_id or wr.part_group_id is null)
    order by wr.part_group_id nulls last limit 1) r on true
         cross join lateral (
    select case
               when r.months is null then false
               when (l.closed_at at time zone 'Europe/Istanbul')::date > l.warranty_start + make_interval(months => r.months) then false
               when r.max_km is not null and l.km > r.max_km then false
               else true end as covered,
           case
               when r.months is null then 'NO_RULE'
               when (l.closed_at at time zone 'Europe/Istanbul')::date > l.warranty_start + make_interval(months => r.months) then 'TIME_EXPIRED'
               when r.max_km is not null and l.km > r.max_km then 'KM_EXCEEDED'
               else 'COVERED' end as reason,
           case when r.months is not null then (l.warranty_start + make_interval(months => r.months))::date end as expires_on) cov
         -- Kısmen onaylananda ilk satır kısmi (%60), diğerleri tam onaylı: durum satırlardan çıkar kuralıyla tutarlı.
         cross join lateral (
    select case
               when l.status = 'APPROVED' then 'APPROVED'
               when l.status = 'REJECTED' then 'REJECTED'
               when l.status = 'PARTIALLY_APPROVED' and l.rn = 1 then 'PARTIAL'
               when l.status = 'PARTIALLY_APPROVED' then 'APPROVED'
           end as decision,
           case
               when l.status = 'REJECTED' then 0
               when l.status = 'PARTIALLY_APPROVED' and l.rn = 1 then round(round(l.quantity * l.unit_price, 2) * 0.6, 2)
               when l.status in ('APPROVED', 'PARTIALLY_APPROVED') then round(l.quantity * l.unit_price, 2)
           end as approved_net,
           case
               when l.status = 'REJECTED' then 'Arıza kullanım hatasından kaynaklanıyor; garanti kapsamı dışında'
               when l.status = 'PARTIALLY_APPROVED' and l.rn = 1 then 'Standart süre ve liste fiyatı üzerinden kısmi onay'
           end as note) d;

-- Yazışma geçmişi: oluştu → gönderildi → (ek bilgi) → karar.
insert into warranty_claim_event (id, claim_id, at, actor_id, actor_name, action, note)
select md5('claim-event:created:' || id)::uuid, id, closed_at, null::uuid, null::varchar, 'CREATED',
       'İş emri ' || work_order_number || ' tamamlandı; taslak oluştu'
from seed_claim
union all
select md5('claim-event:submitted:' || id)::uuid, id, closed_at + interval '2 days', null, dealer_name, 'SUBMITTED', null
from seed_claim where status <> 'DRAFT'
union all
select md5('claim-event:info:' || id)::uuid, id, closed_at + interval '4 days', null, distributor_name, 'INFO_REQUESTED',
       'Arıza kodunu ve kilometre göstergesinin fotoğrafını ekler misiniz?'
from seed_claim where status = 'INFO_REQUESTED'
union all
select md5('claim-event:decided:' || id)::uuid, id, closed_at + interval '6 days', null, distributor_name, 'DECIDED', null
from seed_claim where status in ('APPROVED', 'PARTIALLY_APPROVED', 'REJECTED');
