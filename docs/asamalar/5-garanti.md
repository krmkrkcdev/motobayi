# Aşama 5: Garanti başvurusu ve modüller arası olaylar

## Amaç
- Tamamlanan iş emrinin garanti satırlarını distribütörden talep etmek: bayi gönderir, distribütör satır satır karar verir.
- Modüller arası ilk olay akışını kurmak (outbox + Kafka). 6. aşamada muhasebe aynı altyapıyla dinleyecek.

## Ne yapıldı
- **Yeni platform modülü `platform/messaging`:**
  - `Outbox.publish(topic, anahtar, tür, gövde)`: olayı çağıranın transaction'ında `outbox_event` tablosuna yazar (transaction dışında çağrılırsa hata).
  - `OutboxRelay`: her saniye yayınlanmamış olayları `FOR UPDATE SKIP LOCKED` ile alıp Kafka'ya gönderir, "yayınlandı" işaretler. Hata olursa deneme sayısını ve hatayı yazar, sonra yeniden dener.
  - `ProcessedEvents`: tüketicinin "bu olayı işledim" kaydı (`processed_event`), tekrar gelen mesajı ayıklar.
  - Hata işleyici: 3 deneme, sonra `<topic>-dlt` (dead letter topic).
  - Migration `V0002__outbox.sql`.
- **service:** iş emri tamamlanınca `motobayi.service.work-order-completed` olayı outbox'a yazılır. Sözleşme `service.api.WorkOrderEvents`.
- **catalog:** distribütör politikasına `claim_submission_days` (1-365, varsayılan 30). Migration `V0202`. Servis politikası ekranında yeni alan.
- **Yeni modül `modules/warranty`:**
  - Olayı dinler, garanti satırı varsa taslak başvuru oluşturur (`GB-<yıl>-000001`). Satırlar ve garanti kuralının o günkü sonucu kopyalanır; son gönderim günü hesaplanır.
  - Durumlar: taslak → karar bekliyor ⇄ ek bilgi istendi → onaylandı / kısmen onaylandı / reddedildi.
  - Karar verilince `motobayi.warranty.claim-decided` olayı (6. aşama için).
  - Migration `V0500`: `warranty_claim`, `warranty_claim_line`, `warranty_claim_event` (yazışma geçmişi).
- **REST (`/api/v1/warranty/claims`):**
  - `GET` (durum, metin, iş emri filtresi; sayfalı), `GET /{id}`. Yetki `WARRANTY_CLAIMS:VIEW`.
  - `POST /{id}/submit {version, note}`, `POST /{id}/respond {version, text}`. Bayi, `EDIT`.
  - `POST /{id}/request-info {version, text}`, `POST /{id}/decision {version, lines:[{lineId, decision, approvedAmount, note}], note}`. Distribütör, `APPROVE`.
- **Ekranlar:**
  - Garanti Başvuruları listesi. Varsayılan filtre sırası kullanıcıda olanlar: bayi için taslak ve ek bilgi istenenler, distribütör için karar bekleyenler. Taslaklarda son güne kalan gün.
  - Başvuru detayı: iş emrine bağlantı, satırlar (kural sonucu, karar, onaylanan, gerekçe), talep ve onay toplamları, yazışma geçmişi. Bayi için "Distribütöre gönder" / "Yanıtla", distribütör için "Karar ver" / "Ek bilgi iste".
  - Karar penceresi: satır başına tam onay / kısmi onay / red; kısmi onayda tutar, kısmi ve redde gerekçe zorunlu. Kural dışı satırlar "red" ile başlar.
  - İş emri detayında, tamamlanınca başvuru kutusu ("hazırlanıyor…" → `GB-...`): tutar, son gün, kural dışı satırlar, isteğe bağlı not ve "Distribütöre gönder" düğmesi. Gönderildikten sonra aynı yerde durumu, ek bilgi istenirse yanıt bağlantısı görünür.
- **Seed `V9500`:** 131 geçmiş başvuru, V9401'deki geçmiş iş emirlerinin garanti satırlarından tamamen SQL ile türetilir (betik yok). Kimlikler `md5(...)::uuid`, durum iş emri numarasının `hashtext`'inden; her çalıştırmada aynı. Dağılım: 67 onaylandı, 23 kısmen, 18 reddedildi, 9 karar bekliyor, 8 ek bilgi istendi, 6 taslak (çoğunun süresi dolmuş).

## Kararlar
Ayrıntılar [ADR-0013](../adr/0013-garanti-basvurusu-ve-olaylar.md)'de:
- Taslak, iş emri tamamlanınca kendiliğinden oluşur (kullanıcı kararı).
- Satır bazında tam / kısmi / red ve ek bilgi isteme (kullanıcı kararı).
- Modüller arası iletişim outbox + Kafka ile (kullanıcı kararı); doğrudan çağrı ya da doğrudan Kafka değil.
- Başvuru süresi distribütör politikasında (kullanıcı kararı), taslak oluşurken kopyalanır.
- Başvurunun sonucu satır kararlarından türetilir; ayrıca girilmez.
- Olay sözleşmesi yayıncının `api` paketinde, `schemaVersion` ile.

## Testler
- **Birim (`WarrantyClaimTest`, 7 test):** garanti satırı olmadan taslak oluşmaz, tutarlar, son gün sınırı (son gün dahil), ek bilgi döngüsü, soru açıkken karar verilemez, sonucun satırlardan çıkması, kısmi tutar ve gerekçe kuralları, her satıra tek karar, kararın kesinliği.
- **Entegrasyon (`WarrantyClaimIT`, 7 test, gerçek Kafka ile):**
  - Garanti satırlı iş emri tamamlanır → olay outbox'tan Kafka'ya gider → taslak oluşur (yalnızca garanti satırı, son gün +30, kural sonucu).
  - Garanti satırı olmayan iş emri: olay işlenir, başvuru oluşmaz.
  - Aynı olay iki kez (aynı kimlik) ve farklı kimlikle bir kez daha: tek başvuru.
  - Bozuk mesaj 3 denemeden sonra `-dlt`'ye düşer; "işlendi" kaydı geri alınmıştır.
  - Tam akış: taslağa karar verilemez, gönder, bayi karar veremez (403), başka distribütör ve bayi göremez (403), ek bilgi, yanıt, kısmi onay kuralları (422), kısmen onaylandı, karar olayı outbox'ta, karar kesin.
  - Süresi geçen taslak gönderilemez (`claim.deadline-passed`).
  - Liste kiracıya göre süzülür.
- `CatalogIT`: başvuru süresi doğrulaması (0 → 422) ve güncelleme.
- `ArchitectureTest`: `platform` iş modülü değildir ve hiçbir iş modülüne bağımlı olamaz.
- Toplam: 165 test (birim 75, mimari 7, entegrasyon 83).

## Nasıl denenir
1. `docker compose up -d`, backend ve frontend'i başlatın (yeni migration'lar ve seed kendiliğinden uygulanır).
2. `ege.admin` / `Test1234!`: Garanti Başvuruları "karar bekleyenler" ile açılır. Birini açıp "Karar ver": bir satıra kısmi onay (tutar + gerekçe), diğerine red verin. Sonuç "kısmen onaylandı" olur.
3. `kadikoy.sahip` / `Test1234!`: garanti satırlı bir iş emrini tamamlayın. İş emri ekranında birkaç saniye içinde "Garanti başvurusu GB-... · Taslak" görünür. Başvuruyu açıp not ekleyerek gönderin.
4. Kafka UI (http://localhost:18085): `motobayi.service.work-order-completed` ve `motobayi.warranty.claim-decided` topic'lerinde mesajlar.
5. `ege.admin` ile Katalog → Garanti Kuralları → Servis politikası: başvuru süresini değiştirin; yeni taslakların son günü buna göre hesaplanır.

## Bilinen sınırlar
- Yayınlanmış outbox satırlarını temizleyen iş yok (8. aşama).
- Dead letter topic'teki mesajlar için ekran ya da yeniden gönderme aracı yok.
- Bildirim yok: distribütör yeni başvuruyu listeden görür.
- Başvuruya ayrı fotoğraf eklenmez; kanıt iş emrinin fotoğraflarıdır (bağlantıyla ulaşılır).
- Onaylanan tutarın faturalanması 6. aşamada.

## Öğrenilenler
- **Dual write sorunu ve outbox:** veritabanı ile mesaj kuyruğunun ortak transaction'ı yoktur. Olayı aynı transaction'da tabloya yazıp sonra taşımak, "kayıp olay" ve "hayalet olay" ikisini birden önler.
- **En az bir kez teslim + idempotent tüketici:** "tam bir kez" dağıtık sistemde pahalıdır; tekrar gelebileceğini kabul edip tekrarı ayıklamak daha basittir. İşlendi kaydı işle aynı transaction'da olmalı.
- **`FOR UPDATE SKIP LOCKED`:** veritabanı tablosunu basit bir iş kuyruğu gibi kullanmak; birden çok örnek aynı satırı almaz.
- **Dead letter:** zehirli mesaj (poison pill) kuyruğu durdurmamalı, kaybolmamalı da.
- **Olay sözleşmesi bir API'dir:** yayıncının `api` paketinde durur, sürümlenir; tüketici bilinmeyen alanı yok sayar.
- **Türetilmiş durum:** başvurunun sonucunu satırlardan hesaplamak, iki kaynağın çelişmesini imkânsız kılar.
- **Asenkron arayüz:** sonuç hemen değil birkaç saniye sonra gelir; ekran bunu "hazırlanıyor" diye söyler ve kısa aralıkla yeniden sorar.
- **Kütüphane varsayılanları değişir:** Spring Kafka 4'te dead letter adı `.DLT` değil `-dlt`. Test, beklentiyi değil gerçeği ölçtüğü için bunu yakaladı.
- **SQL ile belirlenimci seed:** `md5(...)::uuid` ve `hashtext(...)` her çalıştırmada aynı sonucu verir; ayrı üretici betiğe gerek kalmadan tutarlı sentetik veri.
