-- Aşama 8: outbox ve processed_event saklama süresi. Temizlik işi eski satırları tarih sırasıyla siler; bu indeksler
-- silinecek satırları tam tablo taraması olmadan bulur.
create index ix_outbox_published on outbox_event (published_at) where published_at is not null;
create index ix_processed_event_at on processed_event (processed_at);
