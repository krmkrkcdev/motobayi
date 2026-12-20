# PikeRO'yu sunucuya kurma

Hedef adres: **https://pikero.devposs.com**. Her şey tek Linux sunucuda, Docker içinde çalışır; dışarıya açık tek kapı
sunucudaki nginx'tir (ya da Nginx Proxy Manager).

```mermaid
flowchart LR
    Z[Ziyaretçi] -->|443| N[nginx<br/>sunucuda]
    N -->|/| W[web<br/>28090]
    N -->|/api/| B[backend<br/>28080]
    N -->|/auth/realms/motobayi/| K[keycloak<br/>28180]
    N -->|/pikero-photos/| S[dosya deposu<br/>28333]
    B --> P[(PostgreSQL)] & R[(Redis)] & Q[[Kafka]]
    K --> P
```

**Gerekenler:** Docker (compose 2.24+), Nginx Proxy Manager ya da nginx + certbot, yaklaşık 1,5 GB boş bellek
(çalışırken ~1,2 GB kullanır, sınırların toplamı 2,4 GB) ve 5 GB boş disk.

## 1. DNS

`devposs.com` alan adının DNS panelinde bir kayıt açın:

| Tür | Ad | Değer |
|---|---|---|
| A | `pikero` | sunucunun IPv4 adresi |

## 2. Uygulama

Kendi bilgisayarınızdan (önerilen: derleme küçük sunucunun belleğini doldurmaz):

```bash
./deploy/gonder.sh devposs
```

İmajları burada sunucunun işlemcisine göre derler, yollar, `/opt/services/motobayi` klasörünü GitHub'daki dala getirir ve
başlatır. Güncellemek için aynı komut yeniden çalıştırılır. Belleği bol bir sunucuda doğrudan orada da derlenebilir:

```bash
git clone git@github.com:krmkrkcdev/motobayi.git /opt/services/motobayi && cd /opt/services/motobayi && ./deploy/kur.sh
```

Betik ilk çalışmada `deploy/.env` dosyasını rastgele şifrelerle üretir, servisler sağlıklı olana kadar
bekler. Veritabanı sentetik demo verisiyle açılır.

## 3. Alan adını bağlama

### Nginx Proxy Manager ile (pikero.devposs.com sunucusu böyle)

NPM kendi konteynerinde çalıştığı için `127.0.0.1`'e değil, ortak `proxy-network` ağından bağlanır. Kurulum bu ağa yalnızca
dışarı açılan dört servisi ekler; veritabanı, Kafka ve Redis görünmez. Ağın adı farklıysa `deploy/.env` içindeki
`PROXY_NETWORK` değiştirilir.

Panel yalnızca sunucunun kendisinden açılır; kendi bilgisayarınızdan tünelle http://localhost:8181 adresine girin:

```bash
ssh -N -L 8181:127.0.0.1:81 devposs
```

Panelde **Hosts → Proxy Hosts → Add Proxy Host**:

| Sekme | Alan | Değer |
|---|---|---|
| Details | Domain Names | `pikero.devposs.com` |
| Details | Scheme / Forward Hostname / Port | `http` / `pikero-web` / `8080` |
| Details | Cache Assets, Block Common Exploits | kapalı |
| SSL | SSL Certificate | Request a new SSL Certificate |
| SSL | Force SSL, HTTP/2 Support | açık |
| Advanced (⚙) | Custom Nginx Configuration | [`nginx/npm-advanced.conf`](nginx/npm-advanced.conf) dosyasının tamamı |

### Doğrudan sunucuya kurulu nginx ile

```bash
sudo certbot certonly --nginx -d pikero.devposs.com --deploy-hook "systemctl reload nginx"
sudo cp deploy/nginx/pikero.devposs.com.conf /etc/nginx/sites-available/
sudo ln -s /etc/nginx/sites-available/pikero.devposs.com.conf /etc/nginx/sites-enabled/
sudo nginx -t && sudo systemctl reload nginx
```

Sıra önemli: nginx dosyası sertifikayı gösterdiği için önce sertifika alınır. `sites-enabled` klasörü olmayan dağıtımlarda
(RHEL, Alma) dosya `/etc/nginx/conf.d/` altına kopyalanır.

`deploy/nginx/web.conf` iki durumda da konteynerin içindedir, elle kopyalanmaz.

## Giriş bilgileri

Giriş sayfasında demo kullanıcılar yereldeki gibi listelenir; birine tıklayan o kullanıcıyla girer. Ortak şifre
`Test1234!` ve bilerek herkese açıktır: **bu kuruluma gerçek veri girmeyin.** `admin` dahil herkes veri ekleyip değiştirebilir.

Deneyenler birbirini engellemesin diye Keycloak'ın "hesabım" sayfası kapalıdır (şifre değiştirilemez), her kurulumda demo
şifreleri eski değerine döner ve fotoğraf deposu ~1 GB ile sınırlıdır.

Gerçek kullanıma geçerken: boş bir veritabanıyla başlayın, `deploy/compose.yaml`'daki iki `SPRING_FLYWAY_...` satırını,
`infra/keycloak/motobayi-realm.json`'daki demo kullanıcıları, `deploy/kur.sh`'taki demo şifresi adımını ve
`infra/keycloak-theme/motobayi/login/theme.properties`'teki `scripts` satırını kaldırın.

## Keycloak yönetim paneli

Dışarıya kapalıdır. Kendi bilgisayarınızdan tünel açıp http://localhost:28180/auth/admin adresine girin
(kullanıcı `admin`, şifre `.env` içindeki `KEYCLOAK_ADMIN_PASSWORD`):

```bash
ssh -L 28180:127.0.0.1:28180 kullanici@sunucu
```

## Günlük, yedek, durdurma

Sunucuda, `/opt/services/motobayi` içinde:

```bash
docker compose -f deploy/compose.yaml logs -f pikero-backend         # günlük
docker compose -f deploy/compose.yaml exec -T pikero-postgres pg_dumpall -U motobayi | gzip > yedek.sql.gz
docker compose -f deploy/compose.yaml down                    # durdur (veriler kalır; -v eklenirse silinir)
```

`deploy/.env` dosyasını ayrıca saklayın. Şifreler yalnızca ilk kurulumda servislere yazılır; `.env` içinde sonradan
değiştirmek çalışan sistemi değiştirmez.

## Sınırlar

- Tek makine, tek Kafka düğümü: gösterim için uygundur, kesintisiz hizmet için değil.
- Otomatik yedek kurulmaz. İzleme (OpenTelemetry, metrikler, Grafana) sunucuda kapalıdır; `deploy/compose.yaml` içindeki
  `MANAGEMENT_...` satırlarından açılır.
