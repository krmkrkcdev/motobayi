-- Aşama 8: arama ve açık iş emri indeksleri.
-- İş emri listesi "içinde geçen" arama yapar (w.number / v.vin / v.plate like '%...%'). B-tree indeks baştan eşleşmeyi
-- hızlandırır, ortadan eşleşmeyi hızlandıramaz; pg_trgm GIN indeksi metni üçlü parçalara bölerek bunu da indeksler.
create index ix_work_order_number_trgm on work_order using gin (number gin_trgm_ops);
create index ix_vehicle_vin_trgm on vehicle using gin (vin gin_trgm_ops);
create index ix_vehicle_plate_trgm on vehicle using gin (plate gin_trgm_ops);
create index ix_customer_name_trgm on customer using gin (lower(full_name) gin_trgm_ops);

-- Açık iş emirleri (pano ve "açık" filtresi): kapanmış kayıtlar yıllar içinde çoğunluğu oluşturur, açıklar azınlıktır.
-- Kısmi indeks yalnızca açık satırları içerir; küçük kalır ve rapor sorgusu kapalı satırlara hiç dokunmaz.
create index ix_work_order_open on work_order (dealer_id, created_at)
    where status not in ('COMPLETED', 'DELIVERED', 'CANCELLED');
create index ix_work_order_open_distributor on work_order (distributor_id, created_at)
    where status not in ('COMPLETED', 'DELIVERED', 'CANCELLED');
