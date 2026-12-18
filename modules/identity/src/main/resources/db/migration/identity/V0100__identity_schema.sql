-- identity modülü şeması.

create table organization (
    id          uuid primary key,
    type        varchar(20)  not null check (type in ('PLATFORM', 'DISTRIBUTOR', 'DEALER')),
    code        varchar(30)  not null unique,
    name        varchar(200) not null,
    tax_number  varchar(11),
    city        varchar(80),
    active      boolean      not null default true,
    version     bigint       not null default 0,
    created_at  timestamptz  not null default now()
);

-- Bayi ↔ distribütör: çoka-çok. Bir bayi birden çok distribütörün markasını satabilir.
create table dealer_distributor (
    dealer_id      uuid not null references organization (id),
    distributor_id uuid not null references organization (id),
    linked_at      timestamptz not null default now(),
    primary key (dealer_id, distributor_id)
);
-- PK (dealer_id, distributor_id) "bayinin distribütörleri" sorgusunu karşılar;
-- ters yön ("distribütörün bayileri") için ayrı indeks gerekir.
create index ix_dealer_distributor_distributor on dealer_distributor (distributor_id);

-- id = Keycloak kullanıcı ID'si (JWT 'sub'). Şifre burada tutulmaz.
create table app_user (
    id              uuid primary key,
    username        varchar(100) not null unique,
    full_name       varchar(200) not null,
    email           varchar(200),
    organization_id uuid         not null references organization (id),
    active          boolean      not null default true,
    version         bigint       not null default 0,
    created_at      timestamptz  not null default now()
);
create index ix_app_user_organization on app_user (organization_id);

create table role (
    id                uuid primary key,
    code              varchar(50)  not null unique,
    name              varchar(100) not null,
    organization_type varchar(20)  not null check (organization_type in ('PLATFORM', 'DISTRIBUTOR', 'DEALER')),
    system            boolean      not null default false,
    version           bigint       not null default 0
);

create table user_role (
    user_id uuid not null references app_user (id) on delete cascade,
    role_id uuid not null references role (id),
    primary key (user_id, role_id)
);
create index ix_user_role_role on user_role (role_id);

-- Uygulamanın ekranları. Koddaki route'larla eşleşir; admin ekranından eklenmez.
create table page (
    code          varchar(60)  primary key,
    title         varchar(100) not null,
    path          varchar(100) not null unique,
    module        varchar(30)  not null,
    sort_order    int          not null,
    max_level     varchar(10)  not null check (max_level in ('VIEW', 'EDIT', 'APPROVE')),
    platform_only boolean      not null default false
);

create table role_page_permission (
    role_id   uuid        not null references role (id) on delete cascade,
    page_code varchar(60) not null references page (code),
    level     varchar(10) not null check (level in ('VIEW', 'EDIT', 'APPROVE')),
    primary key (role_id, page_code)
);
