-- Aşama 5: garanti başvurusu.

create sequence warranty_claim_number_seq;

-- Başvuru, tamamlanan iş emrinin garanti satırlarından oluşur; bir iş emrinin en fazla bir başvurusu olur.
-- İş emri bilgileri olaydan kopyalanır: başvuru, iş emrine sorgu atmadan okunabilir ve karar anındaki hali korunur.
create table warranty_claim (
    id                uuid primary key,
    number            varchar(20)   not null unique,
    work_order_id     uuid          not null unique references work_order (id),
    work_order_number varchar(20)   not null,
    dealer_id         uuid          not null references organization (id),
    distributor_id    uuid          not null references organization (id),
    vehicle_id        uuid          not null references vehicle (id),
    vin               varchar(17)   not null,
    model_id          uuid          not null,
    warranty_start    date          not null,
    km                int           not null,
    complaint         varchar(1000),
    diagnosis         varchar(2000),
    repaired_at       timestamptz   not null,
    submit_deadline   date          not null,   -- tamamlanma günü + politikadaki gün (oluşurken kopyalanır)
    status            varchar(20)   not null
        check (status in ('DRAFT', 'SUBMITTED', 'INFO_REQUESTED', 'APPROVED', 'PARTIALLY_APPROVED', 'REJECTED')),
    submitted_at      timestamptz,
    decided_at        timestamptz,
    created_at        timestamptz   not null,
    updated_at        timestamptz   not null,
    version           bigint        not null default 0
);
create index ix_claim_dealer_status on warranty_claim (dealer_id, status);
create index ix_claim_distributor_status on warranty_claim (distributor_id, status);

create table warranty_claim_line (
    id                  uuid primary key,
    claim_id            uuid           not null references warranty_claim (id),
    position            int            not null,
    work_order_line_id  uuid           not null,
    type                varchar(10)    not null check (type in ('LABOR', 'PART')),
    code                varchar(40)    not null,
    name                varchar(200)   not null,
    quantity            numeric(10, 2) not null,
    unit_price          numeric(14, 2) not null,
    vat_rate            numeric(4, 2)  not null,
    part_group_id       uuid,
    -- Garanti kuralının başvuru oluşurken hesaplanan sonucu (distribütör karar verirken görür)
    covered             boolean        not null,
    coverage_reason     varchar(20)    not null,
    coverage_expires_on date,
    coverage_max_km     int,
    decision            varchar(10)    check (decision in ('APPROVED', 'PARTIAL', 'REJECTED')),
    approved_net        numeric(14, 2),
    decision_note       varchar(1000),
    check ((decision is null) = (approved_net is null))
);
create index ix_claim_line_claim on warranty_claim_line (claim_id, position);

-- Yazışma geçmişi: yalnızca eklenir.
create table warranty_claim_event (
    id         uuid primary key,
    claim_id   uuid          not null references warranty_claim (id),
    at         timestamptz   not null,
    actor_id   uuid,
    actor_name varchar(150),
    action     varchar(20)   not null check (action in ('CREATED', 'SUBMITTED', 'INFO_REQUESTED', 'RESPONDED', 'DECIDED')),
    note       varchar(2000)
);
create index ix_claim_event_claim on warranty_claim_event (claim_id, at);
