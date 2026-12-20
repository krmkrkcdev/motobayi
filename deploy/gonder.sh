#!/usr/bin/env bash
# Kendi bilgisayarınızda çalışır: imajları burada derler, sunucuya yollar, sunucudaki kopyayı günceller ve başlatır.
# Küçük bir sunucuda derleme (Maven + Node) belleği doldurup diğer uygulamaları yavaşlatacağı için.
#   ./deploy/gonder.sh devposs                  # ssh adı; sunucudaki klasör /opt/services/motobayi
#   DAL=baska-dal KLASOR=/opt/x ./deploy/gonder.sh sunucu
set -euo pipefail
cd "$(dirname "$0")/.."
SUNUCU=${1:?ssh adı gerekli, ör. ./deploy/gonder.sh devposs}
KLASOR=${KLASOR:-/opt/services/motobayi}
DAL=${DAL:-$(git branch --show-current)}
DOMAIN=${DOMAIN:-pikero.devposs.com}

[ -z "$(git status --porcelain)" ] || { echo "Kaydedilmemiş değişiklik var; önce commit edin."; exit 1; }
git fetch -q origin "$DAL"
[ "$(git rev-parse HEAD)" = "$(git rev-parse FETCH_HEAD)" ] || { echo "Yerel kopya GitHub'daki $DAL ile aynı değil; önce push edin."; exit 1; }

PLATFORM=linux/$(ssh "$SUNUCU" 'docker version --format "{{.Server.Arch}}"')
docker build --platform "$PLATFORM" -f deploy/backend.Dockerfile -t pikero-backend .
docker build --platform "$PLATFORM" -f deploy/web.Dockerfile -t pikero-web \
  --build-arg VITE_OIDC_AUTHORITY="https://$DOMAIN/auth/realms/motobayi" .
docker save --platform "$PLATFORM" pikero-backend pikero-web | gzip -1 | ssh "$SUNUCU" 'gunzip | docker load'

ssh "$SUNUCU" bash -s -- "$KLASOR" "$DAL" "$DOMAIN" "$(git remote get-url origin | sed -E 's#https://github.com/#git@github.com:#')" <<'UZAK'
set -euo pipefail
if [ -d "$1/.git" ]; then
  git -C "$1" fetch -q origin "$2" && git -C "$1" checkout -q -B "$2" FETCH_HEAD
else
  git clone -q -b "$2" "$4" "$1"
fi
DOMAIN=$3 "$1/deploy/kur.sh" --derleme-yok
UZAK
