-- Aşama 6b seed (yalnızca dev/test): V9600'daki kesilmiş faturaların dış muhasebe aktarım geçmişi.
-- Çoğu aktarılmış; en yeni 40 faturanın bir kısmı "başarısız" (ekranda yeniden deneme gösterilebilsin).
insert into accounting_export (invoice_id, owner_id, invoice_number, status, attempts, last_error, external_ref, payload,
                               created_at, updated_at, exported_at)
select i.id, i.owner_id, i.number,
       case when failed then 'FAILED' else 'EXPORTED' end,
       case when failed then 3 when abs(hashtext(i.number)) % 7 = 0 then 2 else 1 end,
       case when failed then '3 denemeden sonra: Muhasebe programı geçici olarak yanıt veremiyor (503)' end,
       case when failed then null else 'EXT-9' || lpad((row_number() over (order by i.issued_at, i.number))::text, 6, '0') end,
       jsonb_build_object(
           'schemaVersion', 1, 'invoiceId', i.id, 'ownerId', i.owner_id, 'type', i.type, 'number', i.number,
           'issueDate', i.issue_date, 'dueDate', i.issue_date + i.payment_term_days,
           'counterpartyName', i.counterparty_name, 'counterpartyTaxNumber', i.counterparty_tax_number,
           'sourceType', i.source_type, 'sourceNumber', i.source_number,
           'net', i.net_total, 'vat', i.vat_total, 'gross', i.gross_total,
           'issuedAt', to_char(i.issued_at at time zone 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
           'lines', (select coalesce(jsonb_agg(jsonb_build_object(
                         'code', l.code, 'description', l.description, 'quantity', l.quantity, 'unitPrice', l.unit_price,
                         'vatRate', l.vat_rate, 'net', round(l.quantity * l.unit_price, 2),
                         'vat', round(round(l.quantity * l.unit_price, 2) * l.vat_rate / 100, 2)) order by l.position), '[]'::jsonb)
                     from invoice_line l where l.invoice_id = i.id)),
       i.issued_at, i.issued_at + interval '2 seconds',
       case when failed then null else i.issued_at + interval '2 seconds' end
from (select i.*, (recent <= 40 and abs(hashtext(i.number)) % 4 = 0) as failed
      from (select i.*, row_number() over (order by i.issued_at desc, i.number) as recent
            from invoice i
            where i.status = 'ISSUED' and i.number like '%-9_____') i) i;
