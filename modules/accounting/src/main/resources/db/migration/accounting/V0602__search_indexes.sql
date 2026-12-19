-- Aşama 8: fatura ve cari "içinde geçen" araması için trigram indeksleri (bkz. V0402 açıklaması).
create index ix_invoice_counterparty_trgm on invoice using gin (lower(counterparty_name) gin_trgm_ops);
create index ix_invoice_number_trgm on invoice using gin (lower(number) gin_trgm_ops);
create index ix_account_name_trgm on account using gin (lower(name) gin_trgm_ops);
