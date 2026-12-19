-- Aşama 7: rapor okuma modelleri (ADR-0015).
-- Geçmişe dönük, ağır toplamlar materialized view olarak tutulur ve zamanlanmış olarak yenilenir. Anlık olması gereken
-- raporlar (açık iş emirleri, stok) doğrudan sorgulanır. View'lar yalnızca okur; kaynak tablolar kendi modüllerinindir.
-- Her view'da tekil indeks var: "refresh materialized view concurrently" okuyanları bekletmeden yenileyebilsin.

-- Garanti: bayi × distribütör × karar ayı.
create materialized view rpt_warranty_monthly as
select c.dealer_id,
       c.distributor_id,
       date_trunc('month', c.decided_at at time zone 'Europe/Istanbul')::date as month,
       count(*)                                                as claims,
       count(*) filter (where c.status = 'APPROVED')           as approved,
       count(*) filter (where c.status = 'PARTIALLY_APPROVED') as partially_approved,
       count(*) filter (where c.status = 'REJECTED')           as rejected,
       coalesce(sum(l.claimed_net), 0)                         as claimed_net,
       coalesce(sum(l.approved_net), 0)                        as approved_net,
       avg(extract(epoch from c.decided_at - c.submitted_at) / 86400.0) as avg_decision_days
from warranty_claim c
cross join lateral (select sum(round(x.quantity * x.unit_price, 2)) as claimed_net,
                           sum(coalesce(x.approved_net, 0))         as approved_net
                    from warranty_claim_line x
                    where x.claim_id = c.id) l
where c.decided_at is not null
group by 1, 2, 3;

create unique index ux_rpt_warranty_monthly on rpt_warranty_monthly (dealer_id, distributor_id, month);

-- Ciro: kesilmiş satış faturaları eksi satış iadeleri; defter sahibi × cari × ay. KDV hariç.
create materialized view rpt_turnover_monthly as
select i.owner_id,
       i.account_id,
       max(i.counterparty_name)                                     as counterparty_name,
       a.kind                                                       as counterparty_kind,
       a.ref_id                                                     as counterparty_ref_id,
       date_trunc('month', i.issue_date)::date                      as month,
       count(*) filter (where i.type = 'SALES')                     as invoices,
       sum(case when i.type = 'SALES' then i.net_total else -i.net_total end) as net,
       sum(case when i.type = 'SALES' then i.gross_total else -i.gross_total end) as gross
from invoice i
join account a on a.id = i.account_id
where i.status = 'ISSUED'
  and i.type in ('SALES', 'SALES_RETURN')
group by i.owner_id, i.account_id, a.kind, a.ref_id, date_trunc('month', i.issue_date);

create unique index ux_rpt_turnover_monthly on rpt_turnover_monthly (owner_id, account_id, month);

-- Servis verimliliği: bayi × distribütör × kapanış ayı. Teknisyen ataması olmadığı için bayi düzeyinde.
create materialized view rpt_service_monthly as
select w.dealer_id,
       w.distributor_id,
       date_trunc('month', w.closed_at at time zone 'Europe/Istanbul')::date as month,
       count(*)                                                          as work_orders,
       avg(extract(epoch from w.closed_at - w.created_at) / 3600.0)      as avg_lead_hours,
       coalesce(sum(l.labor_hours), 0)                                   as labor_hours,
       coalesce(sum(l.labor_net), 0)                                     as labor_net,
       coalesce(sum(l.part_net), 0)                                      as part_net,
       coalesce(sum(l.warranty_net), 0)                                  as warranty_net
from work_order w
cross join lateral (select sum(x.quantity) filter (where x.type = 'LABOR')                         as labor_hours,
                           sum(round(x.quantity * x.unit_price, 2)) filter (where x.type = 'LABOR') as labor_net,
                           sum(round(x.quantity * x.unit_price, 2)) filter (where x.type = 'PART')  as part_net,
                           sum(round(x.quantity * x.unit_price, 2)) filter (where x.payer = 'WARRANTY') as warranty_net
                    from work_order_line x
                    where x.work_order_id = w.id) l
where w.status in ('COMPLETED', 'DELIVERED')
  and w.closed_at is not null
group by 1, 2, 3;

create unique index ux_rpt_service_monthly on rpt_service_monthly (dealer_id, distributor_id, month);

-- Son yenileme zamanı (ekranda "veriler ... itibarıyla").
create table report_refresh (
    view_name    varchar(60) primary key,
    refreshed_at timestamptz not null,
    duration_ms  bigint      not null
);
