-- İşçilik KDV oranı distribütör politikasına taşındı (iş emri bu oranı kullanır; koda gömülmez).
alter table distributor_policy
    add column labor_vat_rate numeric(4, 2) not null default 20
        check (labor_vat_rate in (0, 1, 10, 20));
