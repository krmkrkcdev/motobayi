-- Aşama 6b: kesilen faturaların dış muhasebe programına aktarım durumu (ADR-0006).
-- Fatura başına tek satır: aynı fatura iki kez aktarılmaz (idempotency anahtarı fatura kimliği).
create table accounting_export (
    invoice_id     uuid primary key references invoice (id),
    owner_id       uuid         not null,
    invoice_number varchar(20)  not null,
    status         varchar(10)  not null check (status in ('PENDING', 'EXPORTED', 'FAILED')),
    attempts       int          not null default 0,
    last_error     varchar(500),
    external_ref   varchar(60),
    payload        jsonb        not null,    -- "yeniden dene" için olayın kendisi
    created_at     timestamptz  not null,
    updated_at     timestamptz  not null,
    exported_at    timestamptz,
    check ((status = 'EXPORTED') = (external_ref is not null))
);

create index ix_accounting_export_owner_status on accounting_export (owner_id, status, updated_at desc);
