#!/usr/bin/env python3
"""
Sentetik araç ve müşteri → modules/service/src/main/resources/db/seed/service/V9400__seed_service.sql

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
serial = 0
for dealer, (city, dists) in DEALERS.items():
    for i in range(25):
        first, last = random.choice(FIRST), random.choice(LAST)
        phone = f"05{random.choice(['32', '33', '42', '44', '05', '55'])}000{random.randint(0, 9999):04d}"
        email = f"{first}.{last}{i}".lower().translate(ASCII) + "@ornek.test" if random.random() < 0.6 else None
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
