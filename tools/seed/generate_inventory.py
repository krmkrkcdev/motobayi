#!/usr/bin/env python3
"""
Sentetik başlangıç stoğu → modules/inventory/src/main/resources/db/seed/inventory/V9300__seed_inventory.sql

Parçaları katalog seed dosyasından okur (önce generate_catalog.py çalışmalı). Sabit tohum: çıktı her seferinde aynı.
- Her distribütörün bir merkez deposu, her bayinin bir deposu (Kadıköy'ün iki deposu) olur.
- Merkezde her parça iki lotla açılır (farklı maliyetler: FIFO'yu ekranda görmek için).
- Bayi depolarına bağlı oldukları distribütörlerin parçalarından bir kısmı açılış bakiyesiyle konur.
- Kadıköy için bazı parçalarda minimum stok, eldeki adedin üstünde tanımlanır (kritik stok listesi dolu olsun).
"""
import random
import re
import uuid
from decimal import Decimal, ROUND_HALF_UP
from pathlib import Path

random.seed(3003)
ROOT = Path(__file__).resolve().parents[2]
CATALOG = ROOT / "modules/catalog/src/main/resources/db/seed/catalog/V9200__seed_catalog.sql"
OUT = ROOT / "modules/inventory/src/main/resources/db/seed/inventory/V9300__seed_inventory.sql"
NS = uuid.UUID("6f1c3f5e-0000-4000-8000-000000000300")

ANADOLU = "c0000000-0000-4000-8000-000000000011"
EGE = "c0000000-0000-4000-8000-000000000021"
DEALERS = {  # bayi → bağlı distribütörler (identity seed ile aynı)
    "c0000000-0000-4000-8000-000000000101": ("KADIKOY", [ANADOLU, EGE]),
    "c0000000-0000-4000-8000-000000000201": ("BORNOVA", [EGE]),
    "c0000000-0000-4000-8000-000000000301": ("CANKAYA", [ANADOLU]),
    "c0000000-0000-4000-8000-000000000401": ("NILUFER", [ANADOLU, EGE]),
    "c0000000-0000-4000-8000-000000000501": ("MURATPASA", [ANADOLU]),
    "c0000000-0000-4000-8000-000000000601": ("SEYHAN", [EGE]),
}
OPENED_AT = "2026-01-02 09:00:00+03"
SECOND_LOT_AT = "2026-06-15 09:00:00+03"


def uid(*parts):
    return str(uuid.uuid5(NS, "/".join(parts)))


def money(x):
    return Decimal(x).quantize(Decimal("0.01"), rounding=ROUND_HALF_UP)


# Katalog seed'inden parça satırlarını oku: (id, distributor_id, code, name, group, unit, price, vat, universal)
part_block = CATALOG.read_text(encoding="utf-8").split("insert into part (")[1].split(";")[0]
parts = [(m[0], m[1], m[2], Decimal(m[3])) for m in
         re.findall(r"\('([0-9a-f-]{36})', '([0-9a-f-]{36})', '([^']+)', '(?:[^']|'')*', '[0-9a-f-]{36}', '\w+', ([0-9.]+)", part_block)]
assert len(parts) >= 500, len(parts)
by_dist = {ANADOLU: [p for p in parts if p[1] == ANADOLU], EGE: [p for p in parts if p[1] == EGE]}

warehouses, items, lots, movements, minimums = [], [], [], [], []


def add_stock(wh, part_id, layers):
    """layers: [(received_at, unit_cost, qty)] → lotlar + bakiye + açılış hareketleri."""
    total = 0
    for i, (at, cost, qty) in enumerate(layers):
        lot = uid("lot", wh, part_id, str(i))
        lots.append(f"('{lot}', '{wh}', '{part_id}', '{at}', {cost}, {qty}, {qty}, 'OPENING', null)")
        movements.append(f"('{uid('mov', lot)}', '{wh}', '{part_id}', 'OPENING', {qty}, {money(cost * qty)}, '{at}', 'OPENING', null, 'AÇILIŞ', null)")
        total += qty
    items.append(f"('{wh}', '{part_id}', {total}, 0)")
    return total


for dist, code in ((ANADOLU, "ANADOLU"), (EGE, "EGE")):
    wh = uid("wh", dist, "MERKEZ")
    warehouses.append(f"('{wh}', '{dist}', 'MERKEZ', 'Merkez Depo', true)")
    for pid, _, pcode, price in by_dist[dist]:
        c1 = money(price * Decimal("0.55"))
        c2 = money(price * Decimal("0.60"))  # ikinci alım daha pahalı: FIFO ile ortalama maliyet farkı görünür
        add_stock(wh, pid, [(OPENED_AT, c1, random.randint(10, 80)), (SECOND_LOT_AT, c2, random.randint(10, 60))])

for dealer, (name, dists) in DEALERS.items():
    whs = [("ANA", "Ana Depo")] + ([("ATASEHIR", "Ataşehir Şube Deposu")] if name == "KADIKOY" else [])
    for wcode, wname in whs:
        wh = uid("wh", dealer, wcode)
        warehouses.append(f"('{wh}', '{dealer}', '{wcode}', '{wname}', false)")
        for dist in dists:
            chosen = random.sample(by_dist[dist], 70 if wcode == "ANA" else 20)
            for pid, _, pcode, price in chosen:
                qty = random.randint(0, 12)
                if qty == 0:
                    items.append(f"('{wh}', '{pid}', 0, 0)")
                    continue
                on_hand = add_stock(wh, pid, [(OPENED_AT, money(price * Decimal("0.75")), qty)])
                if name == "KADIKOY" and wcode == "ANA" and len(minimums) < 25:
                    # Bir kısmının minimumu eldeki adedin üstünde → kritik stok uyarısı
                    minimum = on_hand + random.choice([-2, 1, 3, 5])
                    minimums.append(f"('{dealer}', '{pid}', '{dist}', {max(minimum, 1)})")

out = ["-- OTOMATİK ÜRETİLDİ: tools/seed/generate_inventory.py. Elle düzenlemeyin.",
       "-- SENTETİK başlangıç stoğu; yalnızca dev/test profillerinde yüklenir.", ""]


def insert(table, cols, rows):
    out.append(f"insert into {table} ({cols}) values")
    out.append(",\n".join("    " + r for r in rows) + ";\n")


insert("warehouse", "id, organization_id, code, name, central", warehouses)
insert("stock_item", "warehouse_id, part_id, on_hand, reserved", items)
insert("stock_lot", "id, warehouse_id, part_id, received_at, unit_cost, quantity, remaining, source_type, source_id", lots)
insert("stock_movement", "id, warehouse_id, part_id, type, quantity, total_cost, occurred_at, reference_type, reference_id, reference_no, user_id", movements)
insert("minimum_stock", "dealer_id, part_id, distributor_id, quantity", minimums)
OUT.write_text("\n".join(out), encoding="utf-8")
print(f"{OUT.name}: {len(warehouses)} depo, {len(items)} bakiye, {len(lots)} lot, {len(minimums)} minimum stok")
