#!/usr/bin/env python3
"""
Sentetik katalog verisi üretir → modules/catalog/src/main/resources/db/seed/catalog/V9200__seed_catalog.sql

- Markalar ve modeller KURGUSALDIR (gerçek bir markayla ilişkisi yoktur).
- Sabit tohum (seed) ve uuid5 kullanılır: betik her çalıştığında birebir aynı çıktıyı üretir,
  böylece testler ve ekran görüntüleri tekrarlanabilir olur.

Çalıştırma:  python3 tools/seed/generate_catalog.py
"""
import random
import uuid
from decimal import Decimal, ROUND_HALF_UP
from pathlib import Path

random.seed(2026)
NS = uuid.UUID("6f1c3f5e-0000-4000-8000-000000000000")
OUT = Path(__file__).resolve().parents[2] / "modules/catalog/src/main/resources/db/seed/catalog/V9200__seed_catalog.sql"

ANADOLU = "c0000000-0000-4000-8000-000000000011"
EGE = "c0000000-0000-4000-8000-000000000021"
KADIKOY = "c0000000-0000-4000-8000-000000000101"
NILUFER = "c0000000-0000-4000-8000-000000000401"


def uid(*parts):
    return str(uuid.uuid5(NS, "/".join(parts)))


def money(x):
    return Decimal(x).quantize(Decimal("0.01"), rounding=ROUND_HALF_UP)


def q(s):
    return "null" if s is None else "'" + str(s).replace("'", "''") + "'"


# --- Markalar ve modeller (kurgusal) -------------------------------------------------------
BRANDS = [
    # distribütör, kod, ad, [(model kodu, ad, kategori, cc)]
    (ANADOLU, "KARTAL", "Kartal Motor", [
        ("K125N", "Kartal K125 Naked", "NAKED", 125),
        ("K250N", "Kartal K250 Naked", "NAKED", 250),
        ("K250E", "Kartal K250 Enduro", "ENDURO", 250),
        ("K400A", "Kartal K400 Adventure", "ADVENTURE", 400),
    ]),
    (ANADOLU, "VOLTA", "Volta", [
        ("V50S", "Volta V50 Scooter", "SCOOTER", 50),
        ("V125S", "Volta V125 Scooter", "SCOOTER", 125),
        ("V200M", "Volta V200 Maxi", "SCOOTER", 200),
        ("VE3", "Volta V-E3 Elektrikli", "ELECTRIC", None),
    ]),
    (EGE, "RUZGAR", "Rüzgar", [
        ("R100C", "Rüzgar R100 Cub", "CUB", 100),
        ("R125S", "Rüzgar R125 Scooter", "SCOOTER", 125),
        ("R150K", "Rüzgar R150 Kargo", "CARGO", 150),
        ("R250T", "Rüzgar R250 Touring", "TOURING", 250),
    ]),
]

GROUPS = [
    ("MOTOR", "Motor"), ("YAKIT", "Yakıt Sistemi"), ("ELEKTRIK", "Elektrik"), ("AKU", "Akü"),
    ("FREN", "Fren"), ("SUSP", "Süspansiyon"), ("AKTARMA", "Aktarma"), ("KAPORTA", "Kaporta"),
    ("BAKIM", "Bakım ve Filtre"), ("LASTIK", "Lastik ve Jant"), ("AYDINLATMA", "Aydınlatma"),
]

# (grup, ad şablonu, birim, taban fiyat TL, sadece içten yanmalı mı, sadece elektrikli mi)
PART_TEMPLATES = [
    ("MOTOR", "Piston seti", "SET", 1450, True, False),
    ("MOTOR", "Segman takımı", "SET", 520, True, False),
    ("MOTOR", "Silindir conta", "ADET", 180, True, False),
    ("MOTOR", "Supap seti", "SET", 760, True, False),
    ("MOTOR", "Eksantrik zinciri", "ADET", 640, True, False),
    ("MOTOR", "Buji", "ADET", 140, True, False),
    ("MOTOR", "Yağ pompası", "ADET", 980, True, False),
    ("MOTOR", "Elektrik motoru rulmanı", "ADET", 620, False, True),
    ("MOTOR", "Hub motor kontrol kartı", "ADET", 6400, False, True),
    ("YAKIT", "Karbüratör", "ADET", 2100, True, False),
    ("YAKIT", "Benzin musluğu", "ADET", 260, True, False),
    ("YAKIT", "Yakıt hortumu", "METRE", 45, True, False),
    ("YAKIT", "Gaz teli", "ADET", 210, True, False),
    ("ELEKTRIK", "Marş motoru", "ADET", 1850, True, False),
    ("ELEKTRIK", "Konjektör", "ADET", 1150, True, False),
    ("ELEKTRIK", "CDI ünitesi", "ADET", 990, True, False),
    ("ELEKTRIK", "Kontak anahtarı seti", "SET", 870, False, False),
    ("ELEKTRIK", "Sinyal rölesi", "ADET", 120, False, False),
    ("ELEKTRIK", "Şarj soketi", "ADET", 540, False, True),
    ("ELEKTRIK", "DC-DC dönüştürücü", "ADET", 1900, False, True),
    ("AKU", "Akü 12V", "ADET", 1350, True, False),
    ("AKU", "Lityum batarya paketi 72V", "ADET", 28500, False, True),
    ("FREN", "Ön fren balatası", "SET", 380, False, False),
    ("FREN", "Arka fren balatası", "SET", 340, False, False),
    ("FREN", "Ön fren diski", "ADET", 1450, False, False),
    ("FREN", "Fren merkezi", "ADET", 1250, False, False),
    ("FREN", "Fren hortumu", "ADET", 390, False, False),
    ("SUSP", "Ön amortisör keçesi", "SET", 260, False, False),
    ("SUSP", "Arka amortisör", "ADET", 2400, False, False),
    ("SUSP", "Ön maşa borusu", "ADET", 1950, False, False),
    ("AKTARMA", "Zincir dişli seti", "SET", 1650, True, False),
    ("AKTARMA", "Debriyaj balatası", "SET", 720, True, False),
    ("AKTARMA", "Varyatör kayışı", "ADET", 690, True, False),
    ("AKTARMA", "Varyatör makarası", "SET", 310, True, False),
    ("KAPORTA", "Ön çamurluk", "ADET", 840, False, False),
    ("KAPORTA", "Yan kapak sol", "ADET", 760, False, False),
    ("KAPORTA", "Yan kapak sağ", "ADET", 760, False, False),
    ("KAPORTA", "Ayna seti", "SET", 450, False, False),
    ("KAPORTA", "Sele", "ADET", 1600, False, False),
    ("BAKIM", "Yağ filtresi", "ADET", 120, True, False),
    ("BAKIM", "Hava filtresi", "ADET", 190, True, False),
    ("LASTIK", "Ön lastik", "ADET", 1450, False, False),
    ("LASTIK", "Arka lastik", "ADET", 1650, False, False),
    ("LASTIK", "Ön jant", "ADET", 3200, False, False),
    ("AYDINLATMA", "Far ünitesi", "ADET", 1750, False, False),
    ("AYDINLATMA", "Stop lambası", "ADET", 520, False, False),
    ("AYDINLATMA", "Ön sinyal", "ADET", 180, False, False),
]

# Her modelde kullanılabilen sarf malzemeleri (evrensel parçalar), distribütör başına.
UNIVERSAL = [
    ("BAKIM", "Motor yağı 10W-40 1L", "LITRE", 380), ("BAKIM", "Motor yağı 15W-50 1L", "LITRE", 460),
    ("BAKIM", "Şanzıman yağı 80W-90 1L", "LITRE", 320), ("BAKIM", "Fren hidroliği DOT4 0,5L", "ADET", 210),
    ("BAKIM", "Zincir yağı spreyi", "ADET", 260), ("BAKIM", "Antifriz 1L", "LITRE", 230),
    ("BAKIM", "Kontak temizleyici sprey", "ADET", 190), ("BAKIM", "Gres yağı", "ADET", 150),
    ("ELEKTRIK", "Sigorta seti", "SET", 90), ("ELEKTRIK", "Kablo bağı paketi", "ADET", 45),
    ("LASTIK", "İç lastik 10 inç", "ADET", 240), ("LASTIK", "İç lastik 17 inç", "ADET", 290),
    ("LASTIK", "Sibop seti", "SET", 60), ("KAPORTA", "Vida-somun seti", "SET", 120),
    ("AYDINLATMA", "Ampul H4 12V", "ADET", 110),
]

CC_FACTOR = {50: 0.8, 100: 0.85, 125: 0.9, 150: 0.95, 200: 1.05, 250: 1.15, 400: 1.35, None: 1.1}

LABOR = [
    # kod, ad, varsayılan süre (saat)
    ("BAKIM-1000", "İlk 1.000 km bakımı", "1.0"), ("BAKIM-PERIYODIK", "Periyodik bakım", "1.5"),
    ("YAG-DEGISIM", "Yağ ve filtre değişimi", "0.5"), ("FREN-ON", "Ön fren balatası değişimi", "0.6"),
    ("FREN-ARKA", "Arka fren balatası değişimi", "0.7"), ("FREN-HIDROLIK", "Fren hidroliği değişimi", "0.5"),
    ("ZINCIR-DISLI", "Zincir dişli seti değişimi", "1.2"), ("VARYATOR", "Varyatör bakımı", "1.0"),
    ("DEBRIYAJ", "Debriyaj balatası değişimi", "2.0"), ("AKU", "Akü değişimi", "0.3"),
    ("LASTIK-ON", "Ön lastik değişimi", "0.6"), ("LASTIK-ARKA", "Arka lastik değişimi", "0.9"),
    ("KARBURATOR", "Karbüratör temizliği ve ayarı", "1.3"), ("ELEKTRIK-TESPIT", "Elektrik arıza tespiti", "1.0"),
    ("MOTOR-REVIZYON", "Motor revizyonu", "8.0"), ("AMORTISOR", "Ön amortisör keçe değişimi", "1.8"),
    ("BATARYA-TEST", "Batarya ve şarj sistemi testi", "0.8"),
]
COMBUSTION_ONLY_LABOR = {"YAG-DEGISIM", "ZINCIR-DISLI", "VARYATOR", "DEBRIYAJ", "KARBURATOR", "MOTOR-REVIZYON", "BAKIM-1000"}
ELECTRIC_ONLY_LABOR = {"BATARYA-TEST"}

out = ["-- OTOMATİK ÜRETİLDİ: tools/seed/generate_catalog.py. Elle düzenlemeyin, betiği değiştirip yeniden çalıştırın.",
       "-- SENTETİK veri; markalar ve modeller kurgusaldır. Yalnızca dev/test profillerinde yüklenir.", ""]

brand_rows, model_rows, group_rows, part_rows, fit_rows = [], [], [], [], []
labor_rows, time_rows, rule_rows = [], [], []
models_by_dist = {}

for dist in (ANADOLU, EGE):
    for gcode, gname in GROUPS:
        group_rows.append(f"({q(uid(dist, 'group', gcode))}, {q(dist)}, {q(gcode)}, {q(gname)})")

for dist, bcode, bname, models in BRANDS:
    bid = uid("brand", bcode)
    brand_rows.append(f"({q(bid)}, {q(dist)}, {q(bcode)}, {q(bname)})")
    for mcode, mname, cat, cc in models:
        mid = uid("model", mcode)
        models_by_dist.setdefault(dist, []).append((mid, mcode, cat, cc))
        model_rows.append(f"({q(mid)}, {q(bid)}, {q(mcode)}, {q(mname)}, {q(cat)}, {q(cc) if cc else 'null'})")
        electric = cat == "ELECTRIC"
        seq = 0
        for group, name, unit, base, combustion_only, electric_only in PART_TEMPLATES:
            if (combustion_only and electric) or (electric_only and not electric):
                continue
            seq += 1
            code = f"{bcode[:2]}-{mcode}-{group[:3]}-{seq:03d}"
            price = money(base * CC_FACTOR[cc] * random.uniform(0.9, 1.15))
            pid = uid("part", code)
            part_rows.append(f"({q(pid)}, {q(dist)}, {q(code)}, {q(name + ' - ' + mname)}, "
                             f"{q(uid(dist, 'group', group))}, {q(unit)}, {price}, 20, false)")
            fit_rows.append(f"({q(pid)}, {q(mid)})")

    # Aynı markanın aynı motor hacmindeki modelleri ortak parça kullanır (gerçekçi: platform paylaşımı).
    shared = {}
    for mcode, _, cat, cc in models:
        shared.setdefault(cc, []).append(uid("model", mcode))
    for cc, mids in shared.items():
        if len(mids) > 1 and cc:
            for group, name in (("BAKIM", f"Yağ filtresi {cc}cc ortak"), ("MOTOR", f"Buji {cc}cc ortak")):
                code = f"{bcode[:2]}-ORTAK-{cc}-{group[:3]}"
                pid = uid("part", code)
                part_rows.append(f"({q(pid)}, {q(dist)}, {q(code)}, {q(name)}, {q(uid(dist, 'group', group))}, "
                                 f"'ADET', {money(150 * random.uniform(0.9, 1.1))}, 20, false)")
                fit_rows.extend(f"({q(pid)}, {q(m)})" for m in mids)

for dist in (ANADOLU, EGE):
    prefix = "AN" if dist == ANADOLU else "EG"
    for i, (group, name, unit, base) in enumerate(UNIVERSAL, 1):
        code = f"{prefix}-SARF-{i:03d}"
        part_rows.append(f"({q(uid('part', code))}, {q(dist)}, {q(code)}, {q(name)}, {q(uid(dist, 'group', group))}, "
                         f"{q(unit)}, {money(base)}, 20, true)")

    for lcode, lname, hours in LABOR:
        oid = uid(dist, "labor", lcode)
        labor_rows.append(f"({q(oid)}, {q(dist)}, {q(lcode)}, {q(lname)}, {hours})")
        for mid, mcode, cat, cc in models_by_dist[dist]:
            electric = cat == "ELECTRIC"
            if (lcode in COMBUSTION_ONLY_LABOR and electric) or (lcode in ELECTRIC_ONLY_LABOR and not electric):
                continue
            factor = CC_FACTOR[cc] * (1.15 if cat in ("ADVENTURE", "TOURING") else 1.0)
            if abs(factor - 1.0) > 0.04:
                time_rows.append(f"({q(oid)}, {q(mid)}, {money(Decimal(hours) * Decimal(str(factor)))})")

    # Garanti kuralları: model geneli + parça grubu istisnaları.
    for mid, mcode, cat, cc in models_by_dist[dist]:
        months, km = {"CARGO": (12, 30000), "ELECTRIC": (24, None)}.get(cat, (24, 20000))
        rule_rows.append(f"({q(uid('rule', mid))}, {q(mid)}, null, {months}, {km if km else 'null'})")
        rule_rows.append(f"({q(uid('rule', mid, 'AKU'))}, {q(mid)}, {q(uid(dist, 'group', 'AKU'))}, "
                         f"{36 if cat == 'ELECTRIC' else 6}, null)")
        rule_rows.append(f"({q(uid('rule', mid, 'LASTIK'))}, {q(mid)}, {q(uid(dist, 'group', 'LASTIK'))}, 6, 5000)")


def insert(table, cols, rows):
    out.append(f"insert into {table} ({cols}) values")
    out.append(",\n".join("    " + r for r in rows) + ";\n")


insert("brand", "id, distributor_id, code, name", brand_rows)
insert("vehicle_model", "id, brand_id, code, name, category, engine_cc", model_rows)
insert("part_group", "id, distributor_id, code, name", group_rows)
insert("part", "id, distributor_id, code, name, part_group_id, unit, list_price, vat_rate, universal", part_rows)
insert("part_fitment", "part_id, model_id", fit_rows)
insert("labor_operation", "id, distributor_id, code, name, default_hours", labor_rows)
insert("labor_operation_time", "operation_id, model_id, standard_hours", time_rows)
insert("labor_rate", "id, distributor_id, dealer_id, hourly_rate, valid_from", [
    f"({q(uid('rate', ANADOLU, '2026'))}, {q(ANADOLU)}, null, 850.00, '2026-01-01')",
    f"({q(uid('rate', ANADOLU, '2027'))}, {q(ANADOLU)}, null, 990.00, '2027-01-01')",
    f"({q(uid('rate', ANADOLU, KADIKOY))}, {q(ANADOLU)}, {q(KADIKOY)}, 950.00, '2026-01-01')",
    f"({q(uid('rate', EGE, '2026'))}, {q(EGE)}, null, 800.00, '2026-01-01')",
    f"({q(uid('rate', EGE, NILUFER))}, {q(EGE)}, {q(NILUFER)}, 840.00, '2026-06-01')",
])
insert("warranty_rule", "id, model_id, part_group_id, months, max_km", rule_rows)

OUT.write_text("\n".join(out), encoding="utf-8")
print(f"{OUT.name}: {len(brand_rows)} marka, {len(model_rows)} model, {len(part_rows)} parça, "
      f"{len(fit_rows)} uyumluluk, {len(labor_rows)} işçilik, {len(time_rows)} model süresi, {len(rule_rows)} garanti kuralı")
