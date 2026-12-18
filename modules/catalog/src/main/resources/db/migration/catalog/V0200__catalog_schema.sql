-- catalog modülü şeması. Tüm katalog kayıtları bir distribütöre aittir (distributor_id).
-- organization tablosu identity modülünündür; burada yalnızca yabancı anahtarla referans veriyoruz,
-- kod seviyesinde identity'nin tablolarına erişmiyoruz.

create table brand (
    id             uuid primary key,
    distributor_id uuid         not null references organization (id),
    code           varchar(40)  not null,
    name           varchar(100) collate "tr-TR-x-icu" not null,
    active         boolean      not null default true,
    version        bigint       not null default 0,
    unique (distributor_id, code)
);

create table vehicle_model (
    id        uuid primary key,
    brand_id  uuid         not null references brand (id),
    code      varchar(40)  not null,
    name      varchar(100) collate "tr-TR-x-icu" not null,
    category  varchar(20)  not null
        check (category in ('SCOOTER', 'CUB', 'NAKED', 'ENDURO', 'ADVENTURE', 'TOURING', 'CARGO', 'ELECTRIC')),
    engine_cc int check (engine_cc between 49 and 2000),
    active    boolean      not null default true,
    version   bigint       not null default 0,
    unique (brand_id, code)
);

create table part_group (
    id             uuid primary key,
    distributor_id uuid         not null references organization (id),
    code           varchar(40)  not null,
    name           varchar(100) collate "tr-TR-x-icu" not null,
    unique (distributor_id, code)
);

create table part (
    id             uuid primary key,
    distributor_id uuid          not null references organization (id),
    code           varchar(40)   not null,
    name           varchar(200)  collate "tr-TR-x-icu" not null,
    part_group_id  uuid          not null references part_group (id),
    unit           varchar(10)   not null check (unit in ('ADET', 'SET', 'LITRE', 'METRE')),
    list_price     numeric(14, 2) not null check (list_price >= 0),
    currency       varchar(3)    not null default 'TRY',
    vat_rate       numeric(5, 2) not null check (vat_rate in (0, 1, 10, 20)),
    universal      boolean       not null default false,
    active         boolean       not null default true,
    version        bigint        not null default 0,
    updated_at     timestamptz   not null default now(),
    unique (distributor_id, code)
);
create index ix_part_group on part (part_group_id);
-- Parça adı/kodu içinde arama (lower(name) LIKE '%balata%'): B-tree indeks baştaki % yüzünden kullanılamaz.
-- pg_trgm GIN indeksi metni 3'lü parçalara (trigram) bölerek "içinde geçen" aramayı indeksler.
-- İndeks, sorgudaki ifadeyle birebir aynı olmalı: uygulama lower(name) ile aradığı için indeks de lower(name) üzerinde.
create index ix_part_name_trgm on part using gin (lower(name) gin_trgm_ops);
create index ix_part_code_trgm on part using gin (lower(code) gin_trgm_ops);

-- Parça ↔ model uyumluluğu (çoka-çok). Evrensel parçaların burada satırı olmaz.
create table part_fitment (
    part_id  uuid not null references part (id) on delete cascade,
    model_id uuid not null references vehicle_model (id),
    primary key (part_id, model_id)
);
-- "Bu modele uyan parçalar" sorgusu için ters yön indeksi.
create index ix_part_fitment_model on part_fitment (model_id);

create table labor_operation (
    id             uuid primary key,
    distributor_id uuid          not null references organization (id),
    code           varchar(40)   not null,
    name           varchar(200)  collate "tr-TR-x-icu" not null,
    default_hours  numeric(5, 2) not null check (default_hours > 0),
    active         boolean       not null default true,
    version        bigint        not null default 0,
    unique (distributor_id, code)
);

create table labor_operation_time (
    operation_id   uuid          not null references labor_operation (id) on delete cascade,
    model_id       uuid          not null references vehicle_model (id),
    standard_hours numeric(5, 2) not null check (standard_hours > 0),
    primary key (operation_id, model_id)
);

-- Saat ücretleri silinmez, yeni geçerlilik tarihiyle eklenir (geçmiş iş emirleri o günkü ücretle hesaplanır).
-- dealer_id null = distribütörün varsayılan ücreti. NULLS NOT DISTINCT (PostgreSQL 15+): aynı gün için
-- iki varsayılan ücret girilemesin (normalde NULL'lar birbirinden farklı sayıldığı için kısıt işlemezdi).
create table labor_rate (
    id             uuid primary key,
    distributor_id uuid           not null references organization (id),
    dealer_id      uuid references organization (id),
    hourly_rate    numeric(12, 2) not null check (hourly_rate > 0),
    currency       varchar(3)     not null default 'TRY',
    valid_from     date           not null,
    created_at     timestamptz    not null default now(),
    unique nulls not distinct (distributor_id, dealer_id, valid_from)
);

-- part_group_id null = modelin genel kuralı; dolu = o parça grubu için istisna. max_km null = sınırsız.
create table warranty_rule (
    id            uuid primary key,
    model_id      uuid   not null references vehicle_model (id),
    part_group_id uuid references part_group (id),
    months        int    not null check (months between 1 and 120),
    max_km        int check (max_km > 0),
    version       bigint not null default 0,
    unique nulls not distinct (model_id, part_group_id)
);

-- Distribütörün servis politikası: bayilerdeki iş emirleri bu kurallara uyar (4. aşamada kullanılacak).
create table distributor_policy (
    distributor_id        uuid primary key references organization (id),
    pre_approval_required boolean     not null default false,
    photo_policy          varchar(10) not null default 'OPTIONAL' check (photo_policy in ('REQUIRED', 'OPTIONAL', 'NONE')),
    version               bigint      not null default 0
);
