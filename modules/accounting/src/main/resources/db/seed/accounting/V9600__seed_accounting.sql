-- Aşama 6a seed (yalnızca dev/test): geçmiş iş emirlerinden (V9401) ve garanti kararlarından (V9500) türetilen
-- muhasebe kayıtları. Tamamen SQL, belirlenimci: kimlikler md5(...)::uuid, ödeme davranışı belge numarasının
-- hashtext'inden. Numaralar 9xxxxx aralığında: çalışırken verilen numaralarla (000001'den başlar) çakışmaz.

-- 1) Organizasyon carileri: her bayi ↔ distribütör çifti için iki defterde birer cari.
insert into account (id, owner_id, kind, ref_id, code, name, tax_number, created_at)
select md5('acc-org-' || dd.dealer_id || '-' || dd.distributor_id)::uuid, dd.dealer_id, 'DISTRIBUTOR', dd.distributor_id,
       'CR-91' || lpad((row_number() over (order by dl.code, ds.code))::text, 4, '0'), ds.name, ds.tax_number,
       coalesce(dd.linked_at, now())
from dealer_distributor dd
join organization dl on dl.id = dd.dealer_id
join organization ds on ds.id = dd.distributor_id;

insert into account (id, owner_id, kind, ref_id, code, name, tax_number, created_at)
select md5('acc-org-' || dd.distributor_id || '-' || dd.dealer_id)::uuid, dd.distributor_id, 'DEALER', dd.dealer_id,
       'CR-92' || lpad((row_number() over (order by ds.code, dl.code))::text, 4, '0'), dl.name, dl.tax_number,
       coalesce(dd.linked_at, now())
from dealer_distributor dd
join organization dl on dl.id = dd.dealer_id
join organization ds on ds.id = dd.distributor_id;

-- 2) Müşteri carileri: müşteri ödeyenli satırı olan kapanmış geçmiş iş emirlerinin müşterileri.
create temp table seed_wo on commit drop as
select w.*
from work_order w
where w.number like 'IE-____-9%' and w.status in ('COMPLETED', 'DELIVERED')
  and exists (select 1 from work_order_line l where l.work_order_id = w.id and l.payer = 'CUSTOMER');

insert into account (id, owner_id, kind, ref_id, code, name, phone, email, created_at)
select md5('acc-cus-' || c.id)::uuid, c.dealer_id, 'CUSTOMER', c.id,
       'CR-93' || lpad((row_number() over (order by c.dealer_id, c.full_name, c.id))::text, 4, '0'), c.full_name, c.phone, c.email,
       min(w.created_at)
from customer c
join seed_wo w on w.customer_id = c.id
group by c.id, c.dealer_id, c.full_name, c.phone, c.email;

-- 3) Faturalar (önce geçici tabloda; numara, ayna ve tutarlar hesaplandıktan sonra yazılır).
create temp table seed_inv (
    id uuid, owner_id uuid, type varchar(16), status varchar(10), number varchar(20), account_id uuid,
    cp_name varchar(200), cp_tax varchar(11), cp_org uuid, source_type varchar(16), source_id uuid, source_number varchar(30),
    mirror boolean, counterpart uuid, counterpart_number varchar(20), issue_date date, term int, note varchar(1000),
    created_at timestamptz, issued_at timestamptz,
    net numeric(14, 2) default 0, vat numeric(14, 2) default 0, paid numeric(14, 2) default 0
) on commit drop;

-- 3a) Müşteri faturaları: teslim edilmişler kesilmiş, teslim bekleyenler taslak.
insert into seed_inv (id, owner_id, type, status, account_id, cp_name, source_type, source_id, source_number, mirror, issue_date,
                      term, note, created_at, issued_at)
select md5('inv-wo-' || w.id)::uuid, w.dealer_id, 'SALES', case when w.status = 'DELIVERED' then 'ISSUED' else 'DRAFT' end,
       md5('acc-cus-' || w.customer_id)::uuid, c.full_name, 'WORK_ORDER', w.id, w.number, false,
       case when w.status = 'DELIVERED' then w.closed_at::date end, 0, 'Araç: ' || v.vin, w.closed_at,
       case when w.status = 'DELIVERED' then w.closed_at end
from seed_wo w
join customer c on c.id = w.customer_id
join vehicle v on v.id = w.vehicle_id;

-- 3b) Garanti faturaları: onaylanan tutar için bayiden distribütöre; karardan 3 gün sonra kesilmiş (son günlerdekiler taslak).
insert into seed_inv (id, owner_id, type, status, account_id, cp_name, cp_tax, cp_org, source_type, source_id, source_number, mirror,
                      issue_date, term, note, created_at, issued_at)
select md5('inv-gb-' || g.id)::uuid, g.dealer_id, 'SALES',
       case when g.decided_at::date + 3 <= current_date then 'ISSUED' else 'DRAFT' end,
       md5('acc-org-' || g.dealer_id || '-' || g.distributor_id)::uuid, ds.name, ds.tax_number, g.distributor_id,
       'WARRANTY_CLAIM', g.id, g.number, false,
       case when g.decided_at::date + 3 <= current_date then g.decided_at::date + 3 end, 30,
       'Garanti başvurusu ' || g.number || ', iş emri ' || g.work_order_number, g.decided_at,
       case when g.decided_at::date + 3 <= current_date then g.decided_at + interval '3 days' end
from warranty_claim g
join organization ds on ds.id = g.distributor_id
where g.number like 'GB-____-9%' and g.status in ('APPROVED', 'PARTIALLY_APPROVED');

-- 3c) Numaralar: kesim tarihi sırasıyla.
update seed_inv s set number = n.number
from (select id, 'SF-' || extract(year from issue_date) || '-9' || lpad((row_number() over (order by issue_date, source_number))::text, 5, '0') as number
      from seed_inv where status = 'ISSUED') n
where n.id = s.id;

-- 3d) Ayna alış faturaları: kesilmiş garanti faturalarının distribütör defterindeki eşi.
insert into seed_inv (id, owner_id, type, status, number, account_id, cp_name, cp_tax, cp_org, source_type, source_id, source_number,
                      mirror, counterpart, counterpart_number, issue_date, term, note, created_at, issued_at)
select md5('inv-mirror-' || s.id)::uuid, s.cp_org, 'PURCHASE', 'ISSUED',
       'AF-' || extract(year from s.issue_date) || '-9' || lpad((row_number() over (order by s.issue_date, s.source_number))::text, 5, '0'),
       md5('acc-org-' || s.cp_org || '-' || s.owner_id)::uuid, dl.name, dl.tax_number, s.owner_id, s.source_type, s.source_id,
       s.source_number, true, s.id, s.number, s.issue_date, s.term, s.note, s.created_at, s.issued_at
from seed_inv s
join organization dl on dl.id = s.owner_id
where s.source_type = 'WARRANTY_CLAIM' and s.status = 'ISSUED';

update seed_inv o set counterpart = m.id, counterpart_number = m.number
from seed_inv m where m.mirror and m.counterpart = o.id;

-- 4) Satırlar.
create temp table seed_line (
    id uuid, invoice_id uuid, position int, code varchar(40), description varchar(300), quantity numeric(12, 2),
    unit_price numeric(14, 2), vat_rate numeric(5, 2), source_line_id uuid
) on commit drop;

insert into seed_line
select md5('invl-' || l.id)::uuid, md5('inv-wo-' || l.work_order_id)::uuid,
       row_number() over (partition by l.work_order_id order by l.position), l.code, l.name, l.quantity, l.unit_price, l.vat_rate, l.id
from work_order_line l
join seed_wo w on w.id = l.work_order_id
where l.payer = 'CUSTOMER';

insert into seed_line
select md5('invl-' || cl.id)::uuid, md5('inv-gb-' || cl.claim_id)::uuid,
       row_number() over (partition by cl.claim_id order by cl.position), cl.code,
       case when cl.decision = 'PARTIAL' then cl.name || ' (kısmi onay)' else cl.name end, 1, cl.approved_net, cl.vat_rate, cl.id
from warranty_claim_line cl
where cl.approved_net > 0
  and cl.claim_id in (select source_id from seed_inv where source_type = 'WARRANTY_CLAIM' and not mirror);

insert into seed_line
select md5('invl-m-' || l.id)::uuid, m.id, l.position, l.code, l.description, l.quantity, l.unit_price, l.vat_rate, l.id
from seed_line l
join seed_inv m on m.mirror and m.counterpart = l.invoice_id;

-- 5) Tutarlar: satır bazında kuruşa yuvarlanmış (domain ile aynı kural).
update seed_inv s set net = t.net, vat = t.vat
from (select invoice_id, sum(round(quantity * unit_price, 2)) as net,
             sum(round(round(quantity * unit_price, 2) * vat_rate / 100, 2)) as vat
      from seed_line group by invoice_id) t
where t.invoice_id = s.id;

-- 6) Tahsilat ve ödemeler (tek faturaya tam dağıtılmış).
create temp table seed_pay (
    id uuid, owner_id uuid, direction varchar(12), number varchar(20), account_id uuid, date date, amount numeric(14, 2),
    method varchar(15), invoice_id uuid, invoice_number varchar(20), created_at timestamptz
) on commit drop;

-- 6a) Müşteri faturaları: %70 teslimde tam, %20 yarısı, %10 açık.
insert into seed_pay (id, owner_id, direction, account_id, date, amount, method, invoice_id, invoice_number, created_at)
select md5('pay-' || s.id)::uuid, s.owner_id, 'RECEIPT', s.account_id, s.issue_date,
       case when abs(hashtext(s.number)) % 10 < 7 then s.net + s.vat else round((s.net + s.vat) / 2, 2) end,
       case when abs(hashtext(s.number)) % 3 = 0 then 'CASH' else 'CARD' end, s.id, s.number, s.issued_at
from seed_inv s
where s.source_type = 'WORK_ORDER' and s.status = 'ISSUED' and abs(hashtext(s.number)) % 10 < 9 and s.net + s.vat > 0;

-- 6b) Garanti faturaları: vadesi (30 gün) geçmişlerin %80'i ödenmiş; iki taraf da kendi kaydını tutar
--     (distribütörde ödeme, bayide tahsilat).
create temp table seed_settled on commit drop as
select s.*, least(s.issue_date + 25 + abs(hashtext(s.number)) % 8, current_date) as paid_on
from seed_inv s
where s.source_type = 'WARRANTY_CLAIM' and not s.mirror and s.status = 'ISSUED'
  and s.issue_date + 30 < current_date and abs(hashtext(s.number)) % 10 < 8;

insert into seed_pay (id, owner_id, direction, account_id, date, amount, method, invoice_id, invoice_number, created_at)
select md5('pay-' || s.id)::uuid, s.owner_id, 'RECEIPT', s.account_id, s.paid_on, s.net + s.vat, 'BANK_TRANSFER', s.id, s.number,
       s.paid_on::timestamptz + interval '15 hours'
from seed_settled s;

insert into seed_pay (id, owner_id, direction, account_id, date, amount, method, invoice_id, invoice_number, created_at)
select md5('pay-' || m.id)::uuid, m.owner_id, 'DISBURSEMENT', m.account_id, s.paid_on, m.net + m.vat, 'BANK_TRANSFER', m.id, m.number,
       s.paid_on::timestamptz + interval '11 hours'
from seed_settled s
join seed_inv m on m.id = s.counterpart;

update seed_pay p set number = n.number
from (select id, case direction when 'RECEIPT' then 'TH-' else 'OD-' end || extract(year from date) || '-9'
                 || lpad((row_number() over (partition by direction order by date, invoice_number))::text, 5, '0') as number
      from seed_pay) n
where n.id = p.id;

update seed_inv s set paid = p.amount from seed_pay p where p.invoice_id = s.id;

-- 7) Kalıcı tablolara yazım. (counterpart/original kısıtları ertelenmiş: sıra önemli değil.)
insert into invoice (id, owner_id, type, status, number, account_id, counterparty_name, counterparty_tax_number, counterparty_org_id,
                     source_type, source_id, source_number, mirror, counterpart_invoice_id, counterpart_number, issue_date,
                     payment_term_days, note, net_total, vat_total, gross_total, paid, returned, created_at, issued_at, updated_at)
select id, owner_id, type, status, number, account_id, cp_name, cp_tax, cp_org, source_type, source_id, source_number, mirror,
       counterpart, counterpart_number, issue_date, term, note, net, vat, net + vat, paid, 0, created_at, issued_at,
       coalesce(issued_at, created_at)
from seed_inv;

insert into invoice_line (id, invoice_id, position, code, description, quantity, unit_price, vat_rate, source_line_id)
select id, invoice_id, position, code, description, quantity, unit_price, vat_rate, source_line_id from seed_line;

insert into payment (id, owner_id, direction, number, account_id, date, amount, method, created_at)
select id, owner_id, direction, number, account_id, date, amount, method, created_at from seed_pay;

insert into payment_allocation (payment_id, invoice_id, invoice_number, amount)
select id, invoice_id, invoice_number, amount from seed_pay;

-- 8) Defter: kesilmiş faturalar ve tahsilat/ödemeler.
insert into ledger_entry (id, owner_id, account_id, date, kind, ref_id, ref_number, description, debit, credit, created_at)
select md5('led-' || s.id)::uuid, s.owner_id, s.account_id, s.issue_date, 'INVOICE', s.id, s.number,
       case s.type when 'SALES' then 'Satış faturası · ' else 'Alış faturası · ' end || s.source_number,
       case when s.type = 'SALES' then s.net + s.vat else 0 end, case when s.type = 'PURCHASE' then s.net + s.vat else 0 end,
       s.issued_at
from seed_inv s
where s.status = 'ISSUED';

insert into ledger_entry (id, owner_id, account_id, date, kind, ref_id, ref_number, description, debit, credit, created_at)
select md5('led-' || p.id)::uuid, p.owner_id, p.account_id, p.date, 'PAYMENT', p.id, p.number,
       case p.direction when 'RECEIPT' then 'Tahsilat' else 'Ödeme' end,
       case when p.direction = 'DISBURSEMENT' then p.amount else 0 end, case when p.direction = 'RECEIPT' then p.amount else 0 end,
       p.created_at
from seed_pay p;
