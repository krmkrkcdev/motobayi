-- Aşama 6a: ön muhasebe. Her kayıt bir organizasyonun defterindedir (owner_id); organizasyonlar birbirinin
-- defterini görmez. Organizasyonlar arası faturanın karşı taraftaki aynası, karşı tarafın defterinde ayrı bir kayıttır.

create sequence account_code_seq;
create sequence invoice_number_seq;
create sequence payment_number_seq;

-- Cari hesap. Bakiye burada tutulmaz: cari hareketlerden hesaplanır (tek doğruluk kaynağı).
create table account (
    id         uuid primary key,
    owner_id   uuid         not null references organization (id),
    kind       varchar(12)  not null check (kind in ('CUSTOMER', 'DEALER', 'DISTRIBUTOR', 'SUPPLIER')),
    ref_id     uuid,                     -- bağlı organizasyon ya da iş emri müşterisi; elle açılan caride null
    code       varchar(20)  not null,
    name       varchar(200) not null,
    tax_number varchar(11),
    phone      varchar(20),
    email      varchar(200),
    created_at timestamptz  not null,
    version    bigint       not null default 0,
    unique (owner_id, code),
    check ((kind in ('DEALER', 'DISTRIBUTOR')) <= (ref_id is not null))
);
-- Bir organizasyonun defterinde aynı kaynağa bağlı tek cari olur (olay iki kez gelse de).
create unique index ux_account_ref on account (owner_id, kind, ref_id) where ref_id is not null;
create index ix_account_owner_name on account (owner_id, lower(name));

create table invoice (
    id                      uuid primary key,
    owner_id                uuid          not null references organization (id),
    type                    varchar(16)   not null check (type in ('SALES', 'PURCHASE', 'SALES_RETURN', 'PURCHASE_RETURN')),
    status                  varchar(10)   not null check (status in ('DRAFT', 'ISSUED')),
    number                  varchar(20)   unique,                -- kesilirken verilir
    account_id              uuid          not null references account (id),
    counterparty_name       varchar(200)  not null,              -- kesildiği andaki ad (sonradan değişse de fatura değişmez)
    counterparty_tax_number varchar(11),
    counterparty_org_id     uuid references organization (id),   -- karşı taraf platformdaki bir organizasyonsa
    source_type             varchar(16)   not null check (source_type in ('MANUAL', 'WORK_ORDER', 'WARRANTY_CLAIM', 'TRANSFER', 'RETURN')),
    source_id               uuid,
    source_number           varchar(30),
    mirror                  boolean       not null default false,
    -- Asıl fatura ↔ ayna fatura birbirini gösterir. İkisi aynı transaction'da yazılır; kısıt commit'te denetlenir.
    counterpart_invoice_id  uuid references invoice (id) deferrable initially deferred,
    counterpart_number      varchar(20),
    original_invoice_id     uuid references invoice (id) deferrable initially deferred,   -- iade faturasında
    original_number         varchar(20),
    issue_date              date,
    payment_term_days       int           not null check (payment_term_days between 0 and 365),
    note                    varchar(1000),
    -- Satırlardan hesaplanan toplamlar listeler ve raporlar için saklanır (her kayıtta domain'den yeniden yazılır).
    net_total               numeric(14, 2) not null,
    vat_total               numeric(14, 2) not null,
    gross_total             numeric(14, 2) not null,
    paid                    numeric(14, 2) not null default 0,
    returned                numeric(14, 2) not null default 0,
    created_by              uuid,
    created_at              timestamptz   not null,
    issued_by               uuid,
    issued_at               timestamptz,
    updated_at              timestamptz   not null,
    version                 bigint        not null default 0,
    check ((status = 'DRAFT') = (number is null)),
    check ((status = 'DRAFT') = (issue_date is null)),
    check (paid >= 0 and returned >= 0)
);
-- Olaydan gelen taslak kaynağına göre tekildir: aynı iş emri / başvuru / transfer için tek fatura.
create unique index ux_invoice_source on invoice (owner_id, source_type, source_id)
    where source_type in ('WORK_ORDER', 'WARRANTY_CLAIM', 'TRANSFER') and not mirror;
create index ix_invoice_owner on invoice (owner_id, status, type, issue_date desc);
create index ix_invoice_account on invoice (account_id, status);
create index ix_invoice_source on invoice (source_id);

create table invoice_line (
    id                uuid primary key,
    invoice_id        uuid           not null references invoice (id),
    position          int            not null,
    code              varchar(40),
    description       varchar(300)   not null,
    quantity          numeric(12, 2) not null check (quantity > 0),
    unit_price        numeric(14, 2) not null check (unit_price >= 0),
    vat_rate          numeric(5, 2)  not null check (vat_rate between 0 and 100),
    source_line_id    uuid,
    returned_quantity numeric(12, 2) not null default 0,
    check (returned_quantity between 0 and quantity)
);
create index ix_invoice_line_invoice on invoice_line (invoice_id, position);

-- Tahsilat (RECEIPT) ve ödeme (DISBURSEMENT). Kayıt değişmez.
create table payment (
    id         uuid primary key,
    owner_id   uuid           not null references organization (id),
    direction  varchar(12)    not null check (direction in ('RECEIPT', 'DISBURSEMENT')),
    number     varchar(20)    not null unique,
    account_id uuid           not null references account (id),
    date       date           not null,
    amount     numeric(14, 2) not null check (amount > 0),
    method     varchar(15)    not null check (method in ('CASH', 'BANK_TRANSFER', 'CARD')),
    note       varchar(500),
    created_by uuid,
    created_at timestamptz    not null
);
create index ix_payment_owner on payment (owner_id, date desc);
create index ix_payment_account on payment (account_id);

create table payment_allocation (
    payment_id     uuid           not null references payment (id),
    invoice_id     uuid           not null references invoice (id),
    invoice_number varchar(20)    not null,
    amount         numeric(14, 2) not null check (amount > 0),
    primary key (payment_id, invoice_id)
);
create index ix_allocation_invoice on payment_allocation (invoice_id);

-- Cari hareket (defter). Yalnızca eklenir; bakiye = sum(debit - credit).
create table ledger_entry (
    id          uuid primary key,
    owner_id    uuid           not null references organization (id),
    account_id  uuid           not null references account (id),
    date        date           not null,
    kind        varchar(10)    not null check (kind in ('INVOICE', 'PAYMENT')),
    ref_id      uuid           not null,
    ref_number  varchar(20)    not null,
    description varchar(300)   not null,
    debit       numeric(14, 2) not null default 0 check (debit >= 0),
    credit      numeric(14, 2) not null default 0 check (credit >= 0),
    created_at  timestamptz    not null,
    unique (kind, ref_id)        -- bir belge deftere bir kez yazılır
);
create index ix_ledger_account on ledger_entry (account_id, date, created_at);
