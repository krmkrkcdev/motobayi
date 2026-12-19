#!/usr/bin/env python3
"""
Sentetik araç ve müşteri → modules/service/src/main/resources/db/seed/service/V9400__seed_service.sql
Geçmiş (kapanmış) iş emirleri → .../V9401__seed_service_history.sql

Modelleri katalog seed dosyasından okur (önce generate_catalog.py çalışmalı). Sabit tohum: çıktı her seferinde aynı.
- Her bayiye 25 müşteri ve 35 araç; araçlar yalnızca bayinin çalıştığı distribütörlerin modellerinden.
- Şasi no: kurgusal üretici kodu (marka) + model kodu + yıl harfi + fabrika + sıra no (17 karakter, I/O/Q yok).
- Plaka bayinin il koduyla başlar; km aracın yaşıyla orantılıdır. Bazı araçların garantisi dolmuştur.
- E-posta adresleri ".test" uzantılıdır (gerçek alan adına gitmez); telefonlar "000" bloğuyla kurgusaldır.
"""
import random
import re
import uuid
from datetime import date, timedelta
from pathlib import Path

random.seed(4004)
ROOT = Path(__file__).resolve().parents[2]
CATALOG = ROOT / "modules/catalog/src/main/resources/db/seed/catalog/V9200__seed_catalog.sql"
OUT = ROOT / "modules/service/src/main/resources/db/seed/service/V9400__seed_service.sql"
NS = uuid.UUID("6f1c3f5e-0000-4000-8000-000000000400")
TODAY = date(2026, 12, 18)

ANADOLU = "c0000000-0000-4000-8000-000000000011"
EGE = "c0000000-0000-4000-8000-000000000021"
DEALERS = {  # bayi → (il plaka kodu, bağlı distribütörler); identity seed ile aynı
    "c0000000-0000-4000-8000-000000000101": ("34", [ANADOLU, EGE]),
    "c0000000-0000-4000-8000-000000000201": ("35", [EGE]),
    "c0000000-0000-4000-8000-000000000301": ("06", [ANADOLU]),
    "c0000000-0000-4000-8000-000000000401": ("16", [ANADOLU, EGE]),
    "c0000000-0000-4000-8000-000000000501": ("07", [ANADOLU]),
    "c0000000-0000-4000-8000-000000000601": ("01", [EGE]),
}
WMI = {"KARTAL": "NKA", "VOLTA": "NVL", "RUZGAR": "NRZ"}  # kurgusal üretici kodları
YEAR_CODE = {2022: "N", 2023: "P", 2024: "R", 2025: "S", 2026: "T"}  # VIN 10. hane (I, O, Q, U, Z kullanılmaz)
FIRST = ["Ahmet", "Mehmet", "Ayşe", "Fatma", "Emre", "Zeynep", "Can", "Elif", "Burak", "Selin", "Murat", "Deniz",
         "Kemal", "Esra", "Oğuz", "Gül", "Serkan", "Ebru", "Tolga", "İrem", "Ufuk", "Şule", "Barış", "Çağla"]
LAST = ["Yılmaz", "Kaya", "Demir", "Şahin", "Çelik", "Yıldız", "Aydın", "Öztürk", "Arslan", "Doğan", "Kılıç", "Aslan",
        "Çetin", "Kara", "Koç", "Kurt", "Özdemir", "Polat", "Erdoğan", "Güneş"]
ASCII = str.maketrans("çğıöşüÇĞİÖŞÜ", "cgiosuCGIOSU")


def uid(*parts):
    return str(uuid.uuid5(NS, "/".join(parts)))


def q(s):
    return "'" + s.replace("'", "''") + "'"


text = CATALOG.read_text(encoding="utf-8")
brands = {m[0]: (m[1], m[2]) for m in re.findall(r"\('([0-9a-f-]{36})', '([0-9a-f-]{36})', '([A-Z]+)', '[^']+'\)", text.split("insert into vehicle_model")[0])}
models = [(m[0], m[1], m[2]) for m in re.findall(r"\('([0-9a-f-]{36})', '([0-9a-f-]{36})', '([A-Z0-9]+)', '[^']+', '[A-Z]+', (?:'\d+'|null)\)", text)]
assert len(brands) == 3 and len(models) == 12, (len(brands), len(models))
by_dist = {}
for mid, bid, code in models:
    dist, bcode = brands[bid]
    by_dist.setdefault(dist, []).append((mid, bcode, code))

customers, vehicles = [], []
customer_ids = {}   # bayi → müşteri id'leri (geçmiş iş emirleri için)
vehicle_recs = []   # (id, vin, model_id, model_code, dağıtıcı, bayi, garanti başlangıcı, son km)
serial = 0
for dealer, (city, dists) in DEALERS.items():
    for i in range(25):
        first, last = random.choice(FIRST), random.choice(LAST)
        phone = f"05{random.choice(['32', '33', '42', '44', '05', '55'])}000{random.randint(0, 9999):04d}"
        email = f"{first}.{last}{i}".lower().translate(ASCII) + "@ornek.test" if random.random() < 0.6 else None
        customer_ids.setdefault(dealer, []).append(uid('customer', dealer, str(i)))
        customers.append(f"({q(uid('customer', dealer, str(i)))}, {q(dealer)}, {q(first + ' ' + last)}, {q(phone)}, "
                         f"{q(email) if email else 'null'})")
    for i in range(35):
        dist = random.choice(dists)
        mid, bcode, mcode = random.choice(by_dist[dist])
        start = TODAY - timedelta(days=random.randint(20, 4 * 365))
        serial += 1
        vin = f"{WMI[bcode]}{mcode.ljust(5, 'X')[:5]}0{YEAR_CODE[max(start.year, 2022)]}A{serial:06d}"
        assert len(vin) == 17 and not set(vin) & set("IOQ"), vin
        months = (TODAY - start).days / 30
        km = int(months * random.randint(300, 900))
        plate = f"{city}{''.join(random.choice('ABCDEFGHJKLMNPRSTUVYZ') for _ in range(random.randint(1, 3)))}{random.randint(10, 9999)}" \
            if random.random() < 0.9 else None
        vehicle_recs.append((uid('vehicle', vin), vin, mid, mcode, dist, dealer, start, km))
        vehicles.append(f"({q(uid('vehicle', vin))}, {q(vin)}, {q(mid)}, {q(dist)}, {q(plate) if plate else 'null'}, "
                        f"{q(start.isoformat())}, {km}, {q(dealer)})")

out = ["-- OTOMATİK ÜRETİLDİ: tools/seed/generate_service.py. Elle düzenlemeyin.",
       "-- SENTETİK araç ve müşteri verisi; yalnızca dev/test profillerinde yüklenir.", "",
       "insert into customer (id, dealer_id, full_name, phone, email) values",
       ",\n".join("    " + c for c in customers) + ";", "",
       "insert into vehicle (id, vin, model_id, distributor_id, plate, warranty_start, last_km, registered_by) values",
       ",\n".join("    " + v for v in vehicles) + ";", ""]
OUT.write_text("\n".join(out), encoding="utf-8")
print(f"{OUT.name}: {len(customers)} müşteri, {len(vehicles)} araç")

# --- V9401: geçmiş (kapanmış) iş emirleri, servis geçmişi ekranı için ---
# Ayrı rastgele kaynak: V9400 zaten uygulanmış bir migration, çıktısı birebir aynı kalmalı.
rnd = random.Random(4401)
HISTORY = OUT.with_name("V9401__seed_service_history.sql")
INVENTORY = ROOT / "modules/inventory/src/main/resources/db/seed/inventory/V9300__seed_inventory.sql"
SEED_USER = uid("seed-user")   # geçmiş kayıtları "sistem aktarımı" açmış sayılır

inv = INVENTORY.read_text(encoding="utf-8")
main_warehouse = {m[1]: m[0] for m in re.findall(r"\('([0-9a-f-]{36})', '([0-9a-f-]{36})', 'ANA', 'Ana Depo', false\)", inv)}
ops = {}   # dağıtıcı → [(id, kod, ad, saat)]
for m in re.findall(r"\('([0-9a-f-]{36})', '([0-9a-f-]{36})', '([A-Z0-9-]+)', '([^']+)', ([0-9.]+)\)", text.split("insert into labor_operation ")[1].split(";")[0]):
    ops.setdefault(m[1], []).append((m[0], m[2], m[3], float(m[4])))
parts = {}  # dağıtıcı → [(id, kod, ad, grup, fiyat, kdv, evrensel)]
part_sql = text.split("insert into part (")[1].split(";")[0]
for m in re.findall(r"\('([0-9a-f-]{36})', '([0-9a-f-]{36})', '([A-Z0-9-]+)', '([^']+)', '([0-9a-f-]{36})', '[A-Z]+', ([0-9.]+), ([0-9.]+), (true|false)\)", part_sql):
    parts.setdefault(m[1], []).append((m[0], m[2], m[3], m[4], m[5], m[6], m[7] == "true"))
rates = {}  # (dağıtıcı, bayi|None) → 2026 saat ücreti
for m in re.findall(r"\('[0-9a-f-]{36}', '([0-9a-f-]{36})', (null|'[0-9a-f-]{36}'), ([0-9.]+), '2026-01-01'\)", text):
    rates[(m[0], None if m[1] == "null" else m[1].strip("'"))] = m[2]
assert ops and parts and rates and len(main_warehouse) == 6, (len(ops), len(parts), len(rates), len(main_warehouse))
dealers_of = {}
for d, (_, ds) in DEALERS.items():
    for dist in ds:
        dealers_of.setdefault(dist, []).append(d)

orders, lines = [], []
serial = 0
for vid, vin, mid, mcode, dist, dealer, start, last_km in vehicle_recs:
    age_days = (TODAY - start).days
    if age_days < 150 or last_km < 1500 or rnd.random() < 0.35:
        continue
    visits = rnd.randint(1, min(3, age_days // 150))
    for k in sorted(rnd.sample(range(1, age_days - 30), visits)):
        serial += 1
        when = start + timedelta(days=k)
        km = max(300, int(last_km * k / age_days * rnd.uniform(0.85, 0.98)))
        # Araç bazen başka bir bayide (aynı markanın ağında) servis görmüştür.
        at = dealer if rnd.random() < 0.75 else rnd.choice(dealers_of[dist])
        oid = uid("history", vin, str(k))
        created = f"{when.isoformat()} {rnd.randint(9, 16):02d}:{rnd.choice(['05', '20', '35', '50'])}:00+03"
        closed = f"{(when + timedelta(days=rnd.randint(0, 3))).isoformat()} 17:30:00+03"
        warranty = (when - start).days < 730
        rate = rates.get((dist, at), rates[(dist, None)])
        picked_ops = rnd.sample(ops[dist], rnd.randint(1, 2))
        fitting = [p for p in parts[dist] if p[6] or f"-{mcode}-" in p[1]]
        picked_parts = rnd.sample(fitting, rnd.randint(0, 2))
        complaint = "Periyodik bakım" if picked_ops[0][1].startswith("BAKIM") else picked_ops[0][2]
        status = "DELIVERED" if rnd.random() < 0.9 else "COMPLETED"
        orders.append(f"({q(oid)}, {q(f'IE-{when.year}-9{serial:05d}')}, {q(at)}, {q(dist)}, {q(vid)}, "
                      f"{q(rnd.choice(customer_ids[at]))}, {q(main_warehouse[at])}, {km}, {q(complaint)}, "
                      f"{q(complaint + ' yapıldı')}, {q(status)}, 'Müşteri, yüz yüze', {q(created)}, {q(created)}, "
                      f"{q(SEED_USER)}, {q(closed)}, {q(closed)})")
        pos = 0
        for op_id, code, name, hours in picked_ops:
            pos += 1
            payer = "WARRANTY" if warranty and not code.startswith(("BAKIM", "YAG")) and rnd.random() < 0.5 else "CUSTOMER"
            lines.append(f"({q(uid('history-line', oid, str(pos)))}, {q(oid)}, {pos}, 'LABOR', {q(op_id)}, "
                         f"{q(code)}, {q(name)}, {hours}, {rate}, 20, {q(payer)}, null)")
        for part_id, code, name, group, price, vat, _ in picked_parts:
            pos += 1
            qty = rnd.randint(1, 2)
            payer = "WARRANTY" if warranty and rnd.random() < 0.4 else "CUSTOMER"
            lines.append(f"({q(uid('history-line', oid, str(pos)))}, {q(oid)}, {pos}, 'PART', {q(part_id)}, "
                         f"{q(code)}, {q(name)}, {qty}, {price}, {vat}, {q(payer)}, {q(group)})")

history = ["-- OTOMATİK ÜRETİLDİ: tools/seed/generate_service.py. Elle düzenlemeyin.",
           "-- SENTETİK geçmiş iş emirleri (sistemden önceki kayıtların aktarımı gibi): stok hareketi ve maliyet yok.",
           "-- Numaralar 'IE-<yıl>-9xxxxx' biçiminde: uygulamanın sırasıyla (IE-<yıl>-000001'den başlar) çakışmaz.", "",
           "insert into work_order (id, number, dealer_id, distributor_id, vehicle_id, customer_id, warehouse_id, km, complaint,",
           "                        diagnosis, status, customer_approved_by, customer_approved_at, created_at, created_by,",
           "                        closed_at, updated_at) values",
           ",\n".join("    " + o for o in orders) + ";", "",
           "insert into work_order_line (id, work_order_id, position, type, item_id, code, name, quantity, unit_price, vat_rate,",
           "                             payer, part_group_id) values",
           ",\n".join("    " + l for l in lines) + ";", ""]
HISTORY.write_text("\n".join(history), encoding="utf-8")
print(f"{HISTORY.name}: {len(orders)} geçmiş iş emri, {len(lines)} satır")
