# ADR-0013: Garanti başvurusu ve modüller arası olaylar (outbox + Kafka)

- **Durum:** Kabul edildi
- **Tarih:** 2026-12-19

## Bağlam
- Bayi, garanti kapsamındaki işi yapar ve parasını distribütörden ister. İstek, tamamlanan iş emrinin "ödeyen: garanti" satırlarıdır.
- Distribütör her satıra ayrı karar verir: tam onay, kısmi onay (daha az tutar) ya da red. Karar vermeden önce bayiden ek bilgi isteyebilir.
- Distribütörler, iş bittikten sonra başvurunun ne kadar sürede gönderilmesi gerektiğini kendisi belirler (parametrik).
- İş emri `service` modülünde, başvuru `warranty` modülünde. `service`, garantiyi bilmemelidir. Garanti çökse ya da yavaşlasa da iş emri tamamlanabilmelidir.
- 6. aşamada muhasebe, onaylanan tutardan bayinin distribütöre keseceği faturayı hazırlayacak. Aynı "bir şey oldu, ilgilenen dinlesin" ihtiyacı orada da var.

## Kararlar

### 1. Modüller olayla konuşur: transactional outbox + Kafka
```
service: iş emrini tamamla ─┬─ work_order güncelle ─┐
                            └─ outbox_event ekle ───┴─ tek transaction (commit)
OutboxRelay (zamanlı) ─ yayınlanmamışları oku ─ Kafka'ya gönder ─ "yayınlandı" işaretle
warranty: dinle ─┬─ processed_event ekle (tekrar mı?) ─┐
                 └─ taslak başvuru oluştur ────────────┴─ tek transaction
```
- **Neden doğrudan Kafka'ya değil:** "veritabanına yaz + Kafka'ya gönder" iki ayrı sistemdir, ortak transaction'ları yoktur. Commit olup gönderim başarısız olursa olay kaybolur; gönderip commit başarısız olursa olmamış bir şey yayınlanır. Outbox'ta olay, iş verisiyle aynı transaction'da tabloya yazılır: ya ikisi de olur ya hiçbiri.
- **Neden doğrudan metot çağrısı değil:** `service` → `warranty` çağrısı, iş emrini garantiye bağlar (garanti hatası iş emrini geri alır) ve bağımlılığı ters çevirir. Olayla `service`, kimin dinlediğini bilmez.
- **Aktarıcı (`OutboxRelay`):** `FOR UPDATE SKIP LOCKED` ile satırları kilitler, böylece uygulamanın birden çok örneği aynı olayı iki kez almaz. Gönderim başarısız olursa grup orada durur; aynı anahtarın sonraki olayı öne geçmez (sıra korunur). Hata ve deneme sayısı satıra yazılır.
- **Mesaj anahtarı = kaydın kimliği:** aynı iş emrinin olayları aynı bölüme (partition) gider ve sırayla işlenir.
- **Teslim "en az bir kez":** aktarıcı Kafka'ya gönderip "yayınlandı" yazamadan çökerse olay yeniden gönderilir. Bu bilinçli bir tercih; kaybetmektense tekrarlamak.

### 2. Tüketici idempotent: "işlendi" kaydı + tekil kısıt
- Her olayın kimliği (`event-id` başlığı) tüketici adıyla `processed_event` tablosuna, işin kendisiyle aynı transaction'da eklenir (`on conflict do nothing`). Kayıt zaten varsa olay atlanır.
- İkinci savunma: `warranty_claim.work_order_id` tekildir ve servis "bu iş emrinin başvurusu var mı?" diye bakar. Aynı iş emri için farklı kimlikli bir olay gelse de tek başvuru oluşur.
- İş başarısız olursa "işlendi" kaydı da geri alınır, mesaj yeniden denenir.

### 3. Bozuk mesaj kuyruğu tıkamaz: yeniden deneme + dead letter topic
- Spring Kafka `DefaultErrorHandler`: artan beklemeyle 3 deneme (0,5 s, 1 s, 2 s). Yine olmazsa mesaj `<topic>-dlt` topic'ine, aynı bölüm numarasıyla taşınır.
- Böylece okunamayan bir mesaj arkasındakileri sonsuza kadar bekletmez, kaybolmaz da; incelenip yeniden gönderilebilir.
- Ad Spring Kafka 4'ün kuralına uyar (`-dlt`). Topic'ler uygulamada tanımlıdır (`KafkaAdmin.NewTopics`); broker'da otomatik topic açma kapalı.

### 4. Olay sözleşmesi yayıncının `api` paketinde
- `service.api.WorkOrderEvents.Completed`, `warranty.api.WarrantyEvents.Decided`. Tüketici bu kayıtları okur; ArchUnit modüllerin yalnızca `api` paketine bağımlı olmasına zaten izin verir.
- Olay, tüketicinin geri sormasına gerek kalmayacak kadar veri taşır (event-carried state transfer): araç, km, garanti başlangıcı, satırlar ve ödeyenleri. Müşterinin kişisel verisi taşınmaz, yalnızca kimliği.
- `schemaVersion` alanı: alan eklemek geriye uyumludur (tüketici bilinmeyen alanı yok sayar); alan çıkarmak ya da anlamını değiştirmek sürüm artışı ister.

### 5. Altyapı ayrı bir platform modülünde
- `platform/messaging`: `Outbox` arayüzü, aktarıcı, `ProcessedEvents`, hata işleyici. İş modülleri yalnızca `Outbox.publish(...)` der; Kafka'yı bilmez.
- ArchUnit kuralı: `platform` hiçbir iş modülüne bağımlı olamaz.

### 6. Başvuru modeli
```
DRAFT ─ gönder ─→ SUBMITTED ─ karar ─→ APPROVED | PARTIALLY_APPROVED | REJECTED
                    ↑    │
             yanıtla│    │ek bilgi iste
                    └─ INFO_REQUESTED
```
- **Taslak kendiliğinden oluşur** (kullanıcı kararı): iş emri tamamlanınca garanti satırlarından. Bayi kontrol eder, not ekleyip gönderir. Gönderme iş emri ekranından yapılır, ayrı sayfaya geçmek gerekmez (kullanıcı kararı); tam otomatik gönderme seçilmedi, çünkü gönderilen başvuru geri çekilemez ve bayinin notu olmadan gider.
- **Satırlar kopyalanır:** kod, ad, miktar, birim fiyat, KDV. Başvuru, iş emri sonradan değişse de talep edildiği haliyle kalır.
- **Kural sonucu da kopyalanır:** her satır için katalogdaki garanti kuralının onarım günündeki sonucu (kapsamda / süre doldu / km aşıldı / kural yok, bitiş tarihi, km sınırı). Distribütör karar verirken bunu görür. Kural dışı satır da gönderilebilir: iyi niyet (goodwill) onayı distribütörün kararıdır.
- **Satır kararı (kullanıcı kararı):** tam onay talep edilenin tamamı; kısmi onayda tutar sıfırdan büyük ve talep edilenden küçük olmalı, gerekçe zorunlu; redde gerekçe zorunlu. Her satıra tek karar verilmeli.
- **Başvurunun sonucu satırlardan çıkar:** hepsi tam onay → onaylandı, hepsi red → reddedildi, diğer her durum → kısmen onaylandı. Ayrı bir alan olarak girilmez; tutarsız olamaz.
- **Ek bilgi (kullanıcı kararı):** distribütör soru sorar, başvuru bayiye döner; bayi yanıtlayınca tekrar karar bekler. Soru ve yanıtlar yazışma geçmişinde (`warranty_claim_event`, yalnızca eklenir) kalır.
- **Gönderme süresi (kullanıcı kararı):** distribütör politikasında `claim_submission_days` (1-365, varsayılan 30). Taslak oluşurken son gün hesaplanıp başvuruya yazılır (politika kopyası, ADR-0012 ile aynı fikir). Son gün geçmiş taslak gönderilemez (`claim.deadline-passed`).
- **Karar olayı:** karar verilince `motobayi.warranty.claim-decided` yayınlanır. 6. aşamada muhasebe bu olaydan bayinin distribütöre keseceği faturayı hazırlayacak.
- **Kiracı kuralları:** bayi kendi başvurularını görür ve gönderir; distribütör yalnızca kendi markası ve ağındaki bayilerin başvurularını görür ve karar verir; platform görür, işlem yapmaz. Yetki `WARRANTY_CLAIMS` sayfasından: bayi EDIT, distribütör APPROVE.

## Değerlendirilen seçenekler
- **Spring Modulith olay yayını (`@ApplicationModuleListener` + event publication registry):** aynı outbox fikrini hazır verir ve BOM'u projede zaten var. Elle yazmayı seçtik, çünkü amaç deseni görünür kılmak: tablo, kilit, yeniden deneme ve tekrar ayıklama açıkça okunabiliyor. Modulith'e geçiş ileride küçük bir değişiklik olur.
- **Debezium ile CDC (değişiklik yakalama):** outbox tablosunu veritabanı günlüğünden okur, yoklama gecikmesi yoktur. Ek bir altyapı bileşeni (Kafka Connect) ister; bu ölçekte yoklama yeterli.
- **Kafka transaction'ları (exactly-once):** yalnızca Kafka'dan Kafka'ya akışlarda tam koruma verir; veritabanı yazımını kapsamaz. İdempotent tüketici daha basit ve yeterli.

## Sonuçlar
- Olay en geç bir yoklama aralığı (varsayılan 1 sn) gecikmeyle gider; başvuru taslağı iş emri tamamlandıktan birkaç saniye sonra görünür. İş emri ekranı bu yüzden kısa aralıkla yeniden sorar.
- Outbox tablosu büyür. Yayınlanmışları temizleyen bir iş henüz yok (kısmi indeks sorguyu küçük tutuyor). 8. aşamada saklama süresi eklenecek.
- Dead letter topic'e düşen mesajlar için bir ekran ya da yeniden gönderme aracı yok; şimdilik Kafka UI'dan izleniyor.
