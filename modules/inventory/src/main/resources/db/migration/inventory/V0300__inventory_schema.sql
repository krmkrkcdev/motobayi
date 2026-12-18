-- inventory modülü şeması. part_id katalog modülündeki parçaya yabancı anahtarla bağlanır;
-- kod tarafında katalog tablolarına doğrudan erişilmez (catalog.api kullanılır).

create table warehouse (
    id              uuid primary key,
    organization_id uuid        not null references organization (id),
    code            varchar(30) not null,
    name            varchar(100) collate "tr-TR-x-icu" not null,
    central         boolean     not null default false,
    active          boolean     not null default true,
    unique (organization_id, code)
);

-- Bakiye: depo + parça başına tek satır. Kısıtlar veritabanı seviyesinde de "eksi stok olmaz" kuralını korur;
-- uygulamada bir hata olsa bile tutarsız veri yazılamaz.
create table stock_item (
    warehouse_id uuid not null references warehouse (id),
    part_id      uuid not null references part (id),
    on_hand      int  not null default 0,
    reserved     int  not null default 0,
    primary key (warehouse_id, part_id),
    check (on_hand >= 0 and reserved >= 0 and reserved <= on_hand)
);

-- FIFO maliyet lotları. Tükenen lot silinmez (remaining = 0), geçmiş maliyet izlenebilir kalır.
create table stock_lot (
    id           uuid primary key,
    warehouse_id uuid           not null,
    part_id      uuid           not null,
    received_at  timestamptz    not null,
    unit_cost    numeric(14, 2) not null check (unit_cost >= 0),
    quantity     int            not null check (quantity > 0),
    remaining    int            not null check (remaining >= 0 and remaining <= quantity),
    source_type  varchar(30)    not null,
    source_id    uuid,
    foreign key (warehouse_id, part_id) references stock_item (warehouse_id, part_id)
);
-- Yalnızca açık lotları indeksleyen kısmi (partial) indeks: FIFO sorgusu her zaman "remaining > 0" arar.
create index ix_stock_lot_open on stock_lot (warehouse_id, part_id, received_at) where remaining > 0;

-- Stok defteri (ledger): yalnızca eklenir. Bakiye her an bu tablodan yeniden hesaplanabilir.
create table stock_movement (
    id             uuid primary key,
    warehouse_id   uuid           not null references warehouse (id),
    part_id        uuid           not null references part (id),
    type           varchar(20)    not null,
    quantity       int            not null check (quantity > 0),
    total_cost     numeric(16, 2) not null,
    occurred_at    timestamptz    not null,
    reference_type varchar(30),
    reference_id   uuid,
    reference_no   varchar(40),
    user_id        uuid
);
create index ix_stock_movement_item on stock_movement (warehouse_id, part_id, occurred_at desc);

create table stock_reservation (
    id             uuid primary key,
    warehouse_id   uuid        not null,
    part_id        uuid        not null,
    quantity       int         not null check (quantity > 0),
    reference_type varchar(30) not null,
    reference_id   uuid        not null,
    status         varchar(10) not null check (status in ('ACTIVE', 'CONSUMED', 'RELEASED')),
    created_at     timestamptz not null,
    foreign key (warehouse_id, part_id) references stock_item (warehouse_id, part_id)
);
create index ix_reservation_reference on stock_reservation (reference_type, reference_id);

create sequence transfer_number_seq;

create table stock_transfer (
    id                uuid primary key,
    number            varchar(20) not null unique,
    from_warehouse_id uuid        not null references warehouse (id),
    to_warehouse_id   uuid        not null references warehouse (id),
    from_org_id       uuid        not null references organization (id),
    to_org_id         uuid        not null references organization (id),
    status            varchar(12) not null check (status in ('COMPLETED', 'IN_TRANSIT', 'RECEIVED', 'CANCELLED')),
    note              varchar(500),
    created_by        uuid        not null,
    created_at        timestamptz not null,
    closed_by         uuid,
    closed_at         timestamptz,
    version           bigint      not null default 0
);
create index ix_transfer_from_org on stock_transfer (from_org_id, created_at desc);
create index ix_transfer_to_org on stock_transfer (to_org_id, created_at desc);

create table stock_transfer_line (
    transfer_id uuid           not null references stock_transfer (id),
    line_no     int            not null,
    part_id     uuid           not null references part (id),
    quantity    int            not null check (quantity > 0),
    unit_price  numeric(14, 2),
    primary key (transfer_id, line_no)
);

-- Sevkte tüketilen maliyet katmanları: iptalde aynı maliyetle geri giriş, şirket içi transferde maliyetin taşınması için.
create table stock_transfer_layer (
    transfer_id uuid           not null references stock_transfer (id),
    line_no     int            not null,
    lot_id      uuid           not null references stock_lot (id),
    quantity    int            not null check (quantity > 0),
    unit_cost   numeric(14, 2) not null
);
create index ix_transfer_layer on stock_transfer_layer (transfer_id);

-- Minimum stok: distribütör, kendi parçası için bayi bazında belirler.
create table minimum_stock (
    dealer_id      uuid not null references organization (id),
    part_id        uuid not null references part (id),
    distributor_id uuid not null references organization (id),
    quantity       int  not null check (quantity >= 0),
    primary key (dealer_id, part_id)
);
