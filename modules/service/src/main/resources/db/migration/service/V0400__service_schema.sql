-- service modülü: araç, müşteri, iş emri. model_id / part_id / operation_id katalog kayıtlarına,
-- warehouse_id stok deposuna bağlanır (bütünlük için yabancı anahtar; kod bu tabloları okumaz).

create table vehicle (
    id             uuid primary key,
    vin            varchar(17) not null unique,
    model_id       uuid        not null references vehicle_model (id),
    distributor_id uuid        not null references organization (id),
    plate          varchar(12),
    warranty_start date        not null,
    last_km        int         not null check (last_km >= 0),
    registered_by  uuid        not null references organization (id),
    version        bigint      not null default 0
);
create index ix_vehicle_plate on vehicle (plate);

-- Bayinin müşterisi (kişisel veri; yalnızca bayi görür).
create table customer (
    id        uuid primary key,
    dealer_id uuid         not null references organization (id),
    full_name varchar(150) collate "tr-TR-x-icu" not null,
    phone     varchar(11)  not null,
    email     varchar(200),
    version   bigint       not null default 0
);
create index ix_customer_dealer_name on customer (dealer_id, lower(full_name));
create index ix_customer_dealer_phone on customer (dealer_id, phone);

create sequence work_order_number_seq;

create table work_order (
    id                   uuid primary key,
    number               varchar(20)  not null unique,
    dealer_id            uuid         not null references organization (id),
    distributor_id       uuid         not null references organization (id),
    vehicle_id           uuid         not null references vehicle (id),
    customer_id          uuid         not null references customer (id),
    warehouse_id         uuid         not null references warehouse (id),
    km                   int          not null,
    complaint            varchar(1000) not null,
    diagnosis            varchar(2000),
    status               varchar(30)  not null,
    customer_approved_by varchar(200),
    customer_approved_at timestamptz,
    cancel_reason        varchar(500),
    created_at           timestamptz  not null,
    created_by           uuid         not null,
    closed_at            timestamptz,
    updated_at           timestamptz  not null,
    version              bigint       not null default 0
);
create index ix_work_order_dealer on work_order (dealer_id, created_at desc);
create index ix_work_order_distributor on work_order (distributor_id, created_at desc);
create index ix_work_order_vehicle on work_order (vehicle_id, created_at desc);

-- Satırlar: fiyat, KDV ve ad satır eklenirken katalogdan kopyalanır (snapshot).
create table work_order_line (
    id             uuid primary key,
    work_order_id  uuid           not null references work_order (id),
    position       int            not null,
    type           varchar(10)    not null check (type in ('LABOR', 'PART')),
    item_id        uuid           not null,
    code           varchar(40)    not null,
    name           varchar(200)   not null,
    quantity       numeric(10, 2) not null check (quantity > 0),
    unit_price     numeric(14, 2) not null check (unit_price >= 0),
    vat_rate       numeric(4, 2)  not null,
    payer          varchar(10)    not null check (payer in ('CUSTOMER', 'WARRANTY', 'DEALER')),
    part_group_id  uuid,
    reservation_id uuid references stock_reservation (id),
    cost           numeric(14, 2)
);
create index ix_work_order_line_order on work_order_line (work_order_id, position);
