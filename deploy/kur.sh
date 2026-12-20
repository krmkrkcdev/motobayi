#!/usr/bin/env bash
# PikeRO'yu bu sunucuda kurar ya da günceller. Tekrar çalıştırmak güvenlidir: var olan .env ve veriler korunur.
#   ./deploy/kur.sh                    # alan adı: pikero.devposs.com
#   DOMAIN=baska.alan.adi ./deploy/kur.sh
set -euo pipefail
cd "$(dirname "$0")"

if [ ! -f .env ]; then
  umask 077
  sifre() { openssl rand -hex "$1"; }
  cat > .env <<ENV
DOMAIN=${DOMAIN:-pikero.devposs.com}
DB_PASSWORD=$(sifre 24)
KEYCLOAK_ADMIN_PASSWORD=$(sifre 16)
KEYCLOAK_CLIENT_SECRET=$(sifre 24)
S3_SECRET_KEY=$(sifre 24)
PIKERO_ADMIN_PASSWORD=$(sifre 8)
PIKERO_DEMO_PASSWORD=$(sifre 6)
ENV
  echo "deploy/.env oluşturuldu (rastgele şifreler, yalnızca siz okuyabilirsiniz). Yedekleyin: kaybolursa verilere erişilemez."
fi

docker compose build
docker compose up -d --wait --wait-timeout 600
docker compose ps
echo
echo "Hazır. Giriş şifreleri: grep PIKERO_ $(pwd)/.env"
echo "  PIKERO_ADMIN_PASSWORD → admin kullanıcısı, PIKERO_DEMO_PASSWORD → diğer demo kullanıcılar"
