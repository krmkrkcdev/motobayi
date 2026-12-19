-- Aşama 4b: distribütör ön onayı ve fotoğraflar.

-- İş emri açılırken distribütör politikasından kopyalanan kurallar (politika sonradan değişse de iş emri bunlarla devam eder).
-- Var olan iş emirleri politikanın varsayılanlarıyla (ön onay yok, fotoğraf isteğe bağlı) devam eder.
alter table work_order
    add column pre_approval_required     boolean      not null default false,
    add column photo_policy              varchar(10)  not null default 'OPTIONAL'
        check (photo_policy in ('REQUIRED', 'OPTIONAL', 'NONE')),
    -- Distribütörün son kararı: null = karar yok, true = onay, false = red (not, red gerekçesidir).
    add column distributor_approved      boolean,
    add column distributor_reviewer_id   uuid,
    add column distributor_reviewer_name varchar(150),
    add column distributor_review_note   varchar(1000),
    add column distributor_reviewed_at   timestamptz;

-- Onay bekleyen iş emirleri distribütörün iş listesidir.
create index ix_work_order_distributor_status on work_order (distributor_id, status);

-- Fotoğrafın kendisi nesne deposunda (S3 uyumlu); burada yalnızca bilgisi ve depodaki anahtarı.
create table work_order_photo (
    id               uuid primary key,
    work_order_id    uuid         not null references work_order (id),
    object_key       varchar(200) not null unique,
    content_type     varchar(30)  not null,
    size_bytes       bigint       not null check (size_bytes > 0),
    caption          varchar(200),
    uploaded_by      uuid         not null,
    uploaded_by_name varchar(150),
    uploaded_at      timestamptz  not null
);
create index ix_work_order_photo_order on work_order_photo (work_order_id, uploaded_at);
