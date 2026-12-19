# ADR-0012: Distribütör ön onayı, fotoğraf deposu ve servis geçmişi

- **Durum:** Kabul edildi
- **Tarih:** 2026-12-19

## Bağlam
- Bazı distribütörler garanti kapsamındaki işe başlamadan önce kendisi onay vermek ister; bazıları istemez. Hangisinin istediği koda gömülemez (parametrik yapı).
- Garanti onayı için kanıt gerekir: hasarın, km göstergesinin, şasi numarasının fotoğrafı.
- Bir araç farklı bayilerde servis görebilir. Bayinin, aracın daha önce nerede ve ne yapıldığını bilmesi gerekir; ama başka bayinin fiyatını ve müşterisini görmemelidir.

## Kararlar

### 1. Politika iş emri açılırken kopyalanır
- Distribütörün servis politikası (`pre_approval_required`, `photo_policy`) iş emri açılırken `ServiceRules` olarak iş emrine yazılır.
- Distribütör politikayı sonradan değiştirirse açık iş emirleri eski kurallarla devam eder. Yoksa, onay bekleyen bir iş emri birden "fotoğraf zorunlu" olup takılırdı.
- Fiyat kopyasıyla aynı fikir (ADR-0011): bir iş emri, açıldığı günün koşullarıyla okunur.

### 2. Ön onay yalnızca garanti satırı varsa
```
DIAGNOSIS ─ onaya gönder ─┬─ (ön onay açık VE garanti satırı var) → AWAITING_DISTRIBUTOR_APPROVAL ─ onay → AWAITING_CUSTOMER_APPROVAL
                          │                                                     └─ red (gerekçe zorunlu) → DIAGNOSIS
                          └─ (diğer) ───────────────────────────────────────────────────────────────────→ AWAITING_CUSTOMER_APPROVAL
```
- Distribütör yalnızca kendi ödeyeceği işe karar verir. Tamamen ücretli bir işi bekletmek müşteriyi gereksiz yere bekletir.
- Karar yalnızca markanın distribütöründen gelir (`SERVICE_WORK_ORDERS:APPROVE` + kurum = iş emrindeki distribütör). Bayi bu adımı atlayamaz.
- Red gerekçesi zorunludur: bayi neyi düzelteceğini bilmelidir. Gerekçe iş emrinde saklanır ve yeniden gönderilince silinir.
- Onaydan sonra "revize" edilirse karar silinir: değişen iş, onaylanan iş değildir.

### 3. Fotoğraflar S3 uyumlu nesne deposunda
- Dosya veritabanına değil, nesne deposuna (object storage) yazılır. Veritabanında yalnızca bilgisi ve depodaki anahtarı (`work-orders/{iş emri}/{foto}.{uzantı}`) durur. Veritabanı küçük, yedeği hızlı kalır.
- Uygulama yalnızca S3 protokolünü bilir (`PhotoStorage` portu, AWS SDK). Üretimde AWS S3 ya da başka bir S3 sunucusu ayarla takılır.
- Yerelde **SeaweedFS** kullanılır. Plan MinIO idi; MinIO'nun resmi Docker imajları artık herkese açık değil. Kod S3 konuştuğu için değişiklik yalnızca `compose.yaml` ve test konteynerindedir.
- **Tarayıcı dosyayı depodan doğrudan, imzalı ve 10 dakikalık bir adresle alır** (presigned URL). Yetki kontrolü adresi verirken yapılır. Görsel trafiği backend'den geçmez. Adres değiştirilirse imza bozulur (403).
- **Dosya türü ilk baytlardan anlaşılır** (JPEG, PNG, WebP). Tarayıcının bildirdiği Content-Type ve dosya adı kullanıcının kontrolündedir; onlara güvenilmez. Sınır: 10 MB, iş emri başına 20 fotoğraf.

### 4. Depo ile veritabanı arasındaki tutarlılık
İki ayrı sistem tek bir transaction'a giremez. Sıra, olası tutarsızlığı zararsız yöne çeker:
- **Eklerken:** önce dosya yazılır, sonra kayıt. Kayıt başarısız olursa dosya silinir. O da başarısız olursa geride sahipsiz bir dosya kalır; zararsızdır, temizlenebilir. Ters sıra, kaydı olup dosyası olmayan kırık bir fotoğraf üretirdi.
- **Silerken:** önce kayıt silinir; dosya transaction başarıyla bittikten **sonra** silinir (`afterCommit`). Transaction geri alınırsa dosya yerinde kalır.

### 5. Fotoğraf kuralları
- Politika `REQUIRED` ise onaya göndermek için en az bir fotoğraf gerekir; `NONE` ise fotoğraf eklenemez.
- Fotoğraf yalnızca iş emrinin bayisi tarafından eklenir. Kapanmış iş emrine eklenemez.
- Onaya gönderildikten sonra fotoğraf **silinemez** (kanıt değişmemeli), ama eklenebilir (iş sırasında çekilenler).
- Fotoğraf eklemek iş emrinin sürümünü artırmaz: satırları ve durumu değiştirmez, başka kullanıcının açık ekranını 409'a düşürmez.

### 6. Servis geçmişi: bayi adı görünür, fiyat ve müşteri görünmez
- Aracın markadaki tüm bayilerde **kapanmış** (tamamlanmış ya da teslim edilmiş) iş emirleri listelenir: tarih, km, iş emri no, bayi adı, şikâyet ve yapılan işlemler (kod, ad, miktar, garanti mi).
- Fiyat, maliyet ve müşteri bilgisi yoktur. Başka bayinin kaydına bağlantı verilmez; yalnızca kendi kayıtlarınız açılır.
- Bayi adı görünür: "araç nerede servis gördü" sorusu servisin kendisi için önemlidir ve ticari sır değildir.
- Kimler görür: markayla çalışan bayiler, markanın distribütörü, platform. Başka markanın kullanıcısı için araç "bulunamadı"dır.

## Sonuçlar
- Yeni distribütör politikası eklemek veri işidir; kod değişmez.
- Uygulama durumsuz kalır: fotoğraf dosyaları sunucuda tutulmadığı için birden fazla örnek (instance) çalıştırılabilir.
- Sahipsiz dosyaları silen bir temizlik işi henüz yok (8. aşamaya bırakıldı).
- İmzalı adresler 10 dakika geçerlidir. Ekran listeyi 5 dakikada bir yeniler; bir görsel yüklenemezse liste hemen yeniden çekilir.
