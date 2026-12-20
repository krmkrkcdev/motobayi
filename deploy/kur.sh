#!/usr/bin/env bash
# PikeRO'yu bu sunucuda kurar ya da günceller. Tekrar çalıştırmak güvenlidir: var olan .env ve veriler korunur.
#   ./deploy/kur.sh                    # alan adı: pikero.devposs.com
#   DOMAIN=baska.alan.adi ./deploy/kur.sh
#   ./deploy/kur.sh --derleme-yok      # imajlar deploy/gonder.sh ile hazır geldi
set -euo pipefail
cd "$(dirname "$0")"

if [ ! -f .env ]; then
  umask 077
  sifre() { openssl rand -hex "$1"; }
  cat > .env <<ENV
DOMAIN=${DOMAIN:-pikero.devposs.com}
PROXY_NETWORK=${PROXY_NETWORK:-proxy-network}
DB_PASSWORD=$(sifre 24)
KEYCLOAK_ADMIN_PASSWORD=$(sifre 16)
KEYCLOAK_CLIENT_SECRET=$(sifre 24)
S3_SECRET_KEY=$(sifre 24)
ENV
  echo "deploy/.env oluşturuldu (rastgele şifreler, yalnızca siz okuyabilirsiniz). Yedekleyin: kaybolursa verilere erişilemez."
fi

AG=$(sed -n 's/^PROXY_NETWORK=//p' .env)
docker network inspect "${AG:-proxy-network}" >/dev/null 2>&1 || docker network create "${AG:-proxy-network}" >/dev/null

[ "${1:-}" = "--derleme-yok" ] || docker compose build
docker compose up -d --no-build --wait --wait-timeout 600

# Demo şifresi giriş sayfasında herkese açık yazar. Kimse değiştirip başkalarını dışarıda bırakamasın diye Keycloak'ın
# "hesabım" sayfası kapatılır; demo şifreleri de her kurulumda bilinen değere döner.
KC=http://127.0.0.1:28180/auth
JETON=$(sed -n 's/^KEYCLOAK_ADMIN_PASSWORD=//p' .env | tr -d '\n' |
  curl -fsS "$KC/realms/master/protocol/openid-connect/token" -d grant_type=password -d client_id=admin-cli -d username=admin \
    --data-urlencode password@- | sed -E 's/.*"access_token":"([^"]+)".*/\1/')
kc() { curl -fsS -H @<(echo "Authorization: Bearer $JETON") -H 'Content-Type: application/json' "$@"; }
kimlik() { kc "$KC/admin/realms/motobayi/$1" | sed -nE 's/^\[\{"id":"([^"]+)".*/\1/p'; }
for istemci in account account-console; do
  kc -X PUT "$KC/admin/realms/motobayi/clients/$(kimlik "clients?clientId=$istemci")" -d "{\"clientId\":\"$istemci\",\"enabled\":false}"
done
for kullanici in $(sed -nE 's/^ *"username": "([a-z.]+)",?$/\1/p' ../infra/keycloak/motobayi-realm.json); do
  kc -X PUT "$KC/admin/realms/motobayi/users/$(kimlik "users?exact=true&username=$kullanici")/reset-password" \
    -d '{"type":"password","temporary":false,"value":"Test1234!"}'
done

docker compose ps
echo
echo "Hazır: https://$(sed -n 's/^DOMAIN=//p' .env) (demo kullanıcılar ve ortak şifre giriş sayfasında yazar)"
