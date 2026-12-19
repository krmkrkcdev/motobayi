# Aşama 4b: Distribütör ön onayı, fotoğraflar, servis geçmişi

## Amaç
4a'daki iş emri akışına üç şey eklemek:
- Garanti işine distribütörün önceden onay vermesi (politikası öyle istiyorsa).
- Garanti kanıtı olarak fotoğraflar.
- Aracın markadaki tüm bayilerde gördüğü servisin özeti.

## Ne yapıldı
- **Politikanın kopyası:** iş emri açılırken distribütörün `pre_approval_required` ve `photo_policy` değerleri iş emrine yazılır (`ServiceRules`).
- **Yeni durum `AWAITING_DISTRIBUTOR_APPROVAL`:**
  - Teşhis → onaya gönder. Ön onay açık ve en az bir garanti satırı varsa önce distribütöre, yoksa doğrudan müşteriye gider.
  - Distribütör onaylarsa müşteri onayına geçer. Reddederse (gerekçe zorunlu) teşhise döner; gerekçe bayiye görünür.
  - Bekleme sırasında bayi "revize" ile teşhise dönebilir ya da iptal edebilir.
  - `POST /api/v1/service/work-orders/{id}/distributor-review {version, approved, note}` (`SERVICE_WORK_ORDERS:APPROVE`).
- **Fotoğraflar:**
  - `GET/POST(multipart)/DELETE /api/v1/service/work-orders/{id}/photos`.
  - Dosya S3 uyumlu depoya (yerelde SeaweedFS) yazılır; listede 10 dakikalık imzalı adres döner.
  - Tür ilk baytlardan anlaşılır (JPEG, PNG, WebP). 10 MB, iş emri başına 20 fotoğraf.
  - `REQUIRED` politikada fotoğrafsız onaya gönderilemez; `NONE`'da fotoğraf eklenemez. Onaya gönderildikten sonra silinemez.
- **Servis geçmişi:** `GET /api/v1/service/vehicles/{id}/history`. Kapanmış iş emirleri; bayi adı, km, tarih, işlemler. Fiyat ve müşteri yok.
- **Ekranlar:**
  - İş emri detayı: distribütör adımı (yalnızca gerekiyorsa) çizelgede, "Distribütör onayına gönder" düğmesi, kararın sonucu (onay/red gerekçesi), fotoğraf kartı (yükleme, önizleme, silme), servis geçmişi kartı (satır açılınca işlemler).
  - Distribütör için "Onayla" / "Reddet" düğmeleri. İş emri listesi distribütörde varsayılan olarak "onay bekleyenler" ile açılır.
- **Altyapı:** `compose.yaml`'a `objectstore` (SeaweedFS, port 18333). Testlerde aynı imaj Testcontainers ile çalışır.
- **Seed:**
  - `V9201`: EGE distribütörü "ön onay + fotoğraf zorunlu"; ANADOLU varsayılanda kalır. Aynı uygulamada iki farklı politika.
  - `V9401`: 224 geçmiş iş emri, 561 satır (`tools/seed/generate_service.py`, deterministik). Araçların %25'i başka bayide servis görmüş.

## Kararlar
Ayrıntılar [ADR-0012](../adr/0012-on-onay-fotograf-servis-gecmisi.md)'de:
- Politika açılışta kopyalanır; sonradan değişse de açık iş emri etkilenmez.
- Ön onay yalnızca garanti satırı varsa (kullanıcı kararı).
- Fotoğraf dosyası veritabanında değil nesne deposunda; tarayıcı imzalı adresle doğrudan depodan alır.
- Depo/veritabanı sırası: eklerken önce dosya, silerken dosya commit'ten sonra.
- Servis geçmişinde bayi adı görünür (kullanıcı kararı), fiyat ve müşteri görünmez.
- MinIO yerine SeaweedFS (MinIO imajları artık herkese açık değil; kullanıcı kararı).

## Testler
- **Birim (`WorkOrderTest`, `ImageFormatTest`):** garanti satırı distribütöre gider, ücretli iş atlar, red gerekçesi ve yeniden gönderim, revize sonrası kararın silinmesi, bayinin kararı atlayamaması, fotoğraf politikası, dosya türü tespiti ve boyut sınırı.
- **Entegrasyon (`ApprovalAndPhotoIT`, 10 test, gerçek SeaweedFS ile):**
  - Garanti iş emri: distribütör → müşteri → işlem; karar veren adı kaydedilir.
  - Ücretli iş emri distribütörü atlar.
  - Red gerekçesiz 422; gerekçeyle teşhise döner.
  - Bayi (APPROVE yok) ve başka distribütör karar veremez (403).
  - Fotoğraf zorunluluğu (422), yükleme, imzalı adresle indirme, değiştirilmiş imzanın reddi (403).
  - Resim olmayan dosya reddedilir; onaydan sonra silme kilitli.
  - Servis geçmişi başka bayide görünür, fiyat ve müşteri alanı yok; başka markanın distribütörü için 404. Seed geçmişi km'ye göre yeniden eskiye.
- `CatalogIT` EGE'nin artık seed politikası olduğunu doğrular ve değiştirdiği ANADOLU politikasını varsayılana döndürür (testler aynı veritabanını paylaşır).
- Toplam: 150 test (birim 68, mimari 6, entegrasyon 76).

## Nasıl denenir
1. `docker compose up -d` (yeni `objectstore` servisi de kalkar), backend ve frontend'i başlatın.
2. `kadikoy.sahip` / `Test1234!` ile girin. `NRZR100C0SA000185` (Rüzgar, EGE) için iş emri açın. Servis geçmişi kartında Seyhan ve Kadıköy kayıtları görünür.
3. Teşhise başlayın, ödeyeni "Garanti" olan bir işçilik ekleyin. Düğme "Distribütör onayına gönder" olur.
4. Fotoğrafsız göndermeyi deneyin: politika uyarısı. Fotoğraf ekleyip gönderin.
5. `ege.admin` / `Test1234!` ile girin. Liste onay bekleyenlerle açılır. İş emrini açıp reddedin ya da onaylayın.
6. Kartal (ANADOLU) bir araçla aynı akış: ön onay adımı yoktur, fotoğraf isteğe bağlıdır.

## Bilinen sınırlar
- Sahipsiz dosyaları (kaydı silinmiş ya da kaydı yazılamamış) temizleyen bir iş yok.
- Fotoğraflar sıkıştırılmaz ve küçük önizleme (thumbnail) üretilmez; liste tam boyutlu dosyayı gösterir.
- Distribütöre "yeni onay bekleyen iş" bildirimi yok (Kafka olayları 5. aşamada).
- Garanti başvurusunun kendisi (satırların distribütöre faturalanması) 5. aşamada.

## Öğrenilenler
- **Snapshot (kopya) deseni:** kurallar da fiyatlar gibi kopyalanır; geçmiş kayıt bugünün ayarıyla değil kendi gününün ayarıyla okunur.
- **Nesne deposu ve imzalı adres:** büyük dosya veritabanına girmez. Backend yalnızca "kim görebilir" sorusunu yanıtlar; dosyayı depo verir. İmza, adresin süresini ve içeriğini korur.
- **Magic number:** dosyanın ne olduğu adından değil içeriğinden anlaşılır.
- **İki sistem, bir transaction yok:** işlemleri, başarısızlık durumunda "zararsız artık" bırakacak sırayla yapmak. `TransactionSynchronization.afterCommit` ile geri alınamaz işi commit sonrasına ertelemek.
- **Bağımlılığa değil protokole bağlanmak:** MinIO imajı kalkınca yalnızca yerel sunucu değişti; kod S3 konuştuğu için tek satır Java değişmedi.
- **Paylaşılan test veritabanı:** bir testin değiştirdiği ortak ayar başka testi bozabilir; değiştiren test geri almalıdır.
