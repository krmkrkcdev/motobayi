-- Bayi ve distribütör carisi artık elle de açılabilir. Platformda kayıtlı olmayan bayi/distribütörün bağlı olduğu bir
-- organizasyon yoktur, bu yüzden "bu türlerde ref_id zorunlu" kuralı kalkar (ux_account_ref: kayıtlı olana yine tek cari).
alter table account drop constraint account_check;
