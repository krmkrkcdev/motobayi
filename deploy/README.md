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

**Gerekenler:** Docker (compose 2.24+), Nginx Proxy Manager ya da nginx + certbot, en az 4 GB bellek ve 15 GB boş disk.

## 1. DNS

`devposs.com` alan adının DNS panelinde bir kayıt açın:

| Tür | Ad | Değer |
|---|---|---|
| A | `pikero` | sunucunun IPv4 adresi |

## 2. Uygulama

Projeyi sunucuya alın (depo gizli olduğu için GitHub'da bu sunucuya salt okunur bir "deploy key" tanımlayın), sonra:

```bash
./deploy/kur.sh
```

Betik ilk çalışmada `deploy/.env` dosyasını rastgele şifrelerle üretir, imajları derler, servisler sağlıklı olana kadar
bekler. Veritabanı sentetik demo verisiyle açılır.

## 3. Alan adını bağlama

### Nginx Proxy Manager ile (pikero.devposs.com sunucusu böyle)

NPM kendi konteynerinde çalıştığı için `127.0.0.1`'e değil, `pikero-proxy` ağına bağlanır. Bu ağda yalnızca dışarı açılan
dört servis vardır; veritabanı, Kafka ve Redis görünmez.

```bash
docker ps --filter ancestor=jc21/nginx-proxy-manager --format '{{.Names}}'   # NPM konteynerinin adı
docker network connect pikero-proxy <NPM-konteynerinin-adı>
```

Bağlantı, NPM konteyneri yeniden oluşturulursa kaybolur. Kalıcı olması için NPM'in kendi compose dosyasına da yazın:

```yaml
services:
  app:                       # NPM servisinin adı
    networks: [default, pikero-proxy]
networks:
  pikero-proxy:
    external: true
```

Sonra NPM panelinde **Hosts → Proxy Hosts → Add Proxy Host**:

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

```bash
grep PIKERO_ deploy/.env
```

`PIKERO_ADMIN_PASSWORD` yalnızca `admin` kullanıcısınındır; diğer demo kullanıcılar (`kadikoy.sahip`, `anadolu.admin`…)
`PIKERO_DEMO_PASSWORD` ile girer. Yereldeki `Test1234!` sunucuda çalışmaz ve giriş sayfasındaki demo listesi sunucuda çıkmaz.

## Keycloak yönetim paneli

Dışarıya kapalıdır. Kendi bilgisayarınızdan tünel açıp http://localhost:28180/auth/admin adresine girin
(kullanıcı `admin`, şifre `.env` içindeki `KEYCLOAK_ADMIN_PASSWORD`):

```bash
ssh -L 28180:127.0.0.1:28180 kullanici@sunucu
```

## Güncelleme, yedek, durdurma

```bash
git pull && ./deploy/kur.sh                                   # güncelle (veriler kalır)
docker compose -f deploy/compose.yaml logs -f backend         # günlük
docker compose -f deploy/compose.yaml exec -T postgres pg_dumpall -U motobayi | gzip > yedek.sql.gz
docker compose -f deploy/compose.yaml down                    # durdur (veriler kalır; -v eklenirse silinir)
```

`deploy/.env` dosyasını ayrıca saklayın. Şifreler yalnızca ilk kurulumda servislere yazılır; `.env` içinde sonradan
değiştirmek çalışan sistemi değiştirmez.

## Sınırlar

- Tek makine, tek Kafka düğümü: gösterim için uygundur, kesintisiz hizmet için değil.
- Otomatik yedek ve izleme (Grafana) kurulmaz.
