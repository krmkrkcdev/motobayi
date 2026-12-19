-- Transactional outbox: modül, olayı iş verisiyle AYNI transaction'da bu tabloya yazar.
-- Transaction geri alınırsa olay da yok olur; commit olursa olay kesin kaydedilmiştir.
-- Ayrı bir aktarıcı (OutboxRelay) yayınlanmamış satırları sırayla Kafka'ya gönderir.
create table outbox_event (
    id           uuid primary key,
    topic        varchar(200)  not null,
    message_key  varchar(100)  not null,   -- aynı anahtarın mesajları aynı bölüme (partition) gider: sıra korunur
    event_type   varchar(100)  not null,
    payload      jsonb         not null,
    created_at   timestamptz   not null,
    published_at timestamptz,
    attempts     int           not null default 0,
    last_error   varchar(1000)
);
-- Yalnızca yayınlanmamış satırları içeren kısmi indeks: tablo büyüse de aktarıcının sorgusu küçük kalır.
create index ix_outbox_pending on outbox_event (created_at) where published_at is null;

-- Tüketicinin "bu olayı işledim" kaydı. Kafka bir mesajı birden fazla kez teslim edebilir (en az bir kez);
-- kayıt, işin kendisiyle aynı transaction'da eklenir, böylece aynı olay ikinci kez işlenmez (idempotent tüketici).
create table processed_event (
    consumer     varchar(100) not null,
    event_id     uuid         not null,
    processed_at timestamptz  not null,
    primary key (consumer, event_id)
);
