#!/usr/bin/env bash
# Aşama 8: basit yük testi (ApacheBench, macOS'ta hazır gelir: /usr/sbin/ab).
# Yerel geliştirme ortamında çalışır: backend 18080, Keycloak 18180, seed kullanıcısı.
#
#   perf/yuk-testi.sh                 # varsayılan: 2000 istek, 20 eşzamanlı
#   N=5000 C=50 perf/yuk-testi.sh
#
# İstek sınırı (kullanıcı başına 100/sn) bu testi 429'la keser. Ham kapasiteyi ölçmek için backend'i sınır yükseltilmiş
# başlatın:  ./mvnw -o -q -pl app spring-boot:run -Dspring-boot.run.profiles=dev \
#              -Dspring-boot.run.arguments=--motobayi.security.rate-limit.limit-for-period=100000
set -euo pipefail

N=${N:-2000}
C=${C:-20}
API=${API:-http://localhost:18080}
KC=${KC:-http://localhost:18180/realms/motobayi/protocol/openid-connect/token}
# Seed (sentetik) kullanıcı: infra/keycloak/motobayi-realm.json
USERNAME=${USERNAME:-kadikoy.sahip}
PASSWORD=${PASSWORD:-Test1234!}

TOKEN=$(curl -sf -d grant_type=password -d client_id=motobayi-web -d "username=$USERNAME" --data-urlencode "password=$PASSWORD" "$KC" \
  | python3 -c 'import json,sys; print(json.load(sys.stdin)["access_token"])')

run() {
  local name=$1 path=$2
  local out
  out=$(ab -q -n "$N" -c "$C" -H "Authorization: Bearer $TOKEN" -H "Accept-Encoding: gzip" "$API$path" 2>&1)
  local rps p50 p95 p99 non2xx
  rps=$(awk '/Requests per second/ {print $4}' <<<"$out")
  p50=$(awk '$1=="50%" {print $2}' <<<"$out")
  p95=$(awk '$1=="95%" {print $2}' <<<"$out")
  p99=$(awk '$1=="99%" {print $2}' <<<"$out")
  non2xx=$(awk '/Non-2xx responses/ {print $3}' <<<"$out")
  printf "| %-34s | %8s | %5s | %5s | %5s | %6s |\n" "$name" "$rps" "$p50" "$p95" "$p99" "${non2xx:-0}"
}

echo "N=$N, eşzamanlı=$C, kullanıcı=$USERNAME"
echo "| Uç nokta                           | istek/sn |  p50 |  p95 |  p99 | 2xx dışı |"
echo "|---|---|---|---|---|---|"
run "Oturum (/me, Redis önbellek)"     "/api/v1/me"
run "İş emri listesi (sayfa 1)"         "/api/v1/service/work-orders?size=20"
run "İş emri araması (trigram)"         "/api/v1/service/work-orders?size=20&q=9001"
run "Fatura listesi"                    "/api/v1/accounting/invoices?size=20"
run "Rapor: açık iş emirleri (anlık)"   "/api/v1/reports/work-orders"
run "Rapor: ciro (okuma modeli)"        "/api/v1/reports/turnover"
run "Rapor: stok değeri (FIFO, anlık)"  "/api/v1/reports/stock"
