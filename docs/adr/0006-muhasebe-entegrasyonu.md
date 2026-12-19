# ADR-0006: Harici muhasebe aktarımı: adapter + simülatör + Resilience4j

- **Durum:** Kabul edildi, uygulandı (aşama 6b, [belge](../asamalar/6b-muhasebe-aktarimi.md))
- **Tarih:** 2026-12-18

## Bağlam
Her bayi/şirket farklı bir muhasebe programı (Zirve, Logo, Mikro, ...) kullanabilir ve
gerçek bir API'ye erişimimiz yok. Yine de faturaların harici sisteme güvenilir şekilde
aktarılması gerekiyor. Harici sistem yavaş olabilir, kapalı olabilir, aynı kaydı iki kez
alırsa mükerrer fatura oluşur.

## Karar
- `AccountingExportPort` adında **tek bir port** (arayüz). Gerçek bir program için yeni bir
  adapter yazmak yeterli; uygulamanın geri kalanı değişmez.
- İlk ve tek adapter: **simülatör**. Yapılandırılabilir gecikme ve hata oranı üretir
  (gerçek dünya davranışını taklit eder).
- Aktarım, "fatura kesildi" olayını dinleyen Kafka consumer'ı ile asenkron yapılır;
  kullanıcı fatura keserken harici sistemi beklemez.
- **Resilience4j** ile:
  - *Timeout:* harici sistem 3 sn içinde cevap vermezse çağrı kesilir.
  - *Retry:* geçici hatalarda artan bekleme süresiyle (exponential backoff) birkaç kez yeniden dener.
  - *Circuit breaker:* hata oranı eşiği aşılırsa bir süre hiç çağrı yapmaz ("devre açık"),
    böylece çökmüş sisteme yük bindirmez ve kendi thread'lerimizi bloke etmez.
- **Idempotency:** her aktarım fatura ID'siyle anahtarlanır; aynı fatura iki kez aktarılmaz.
- Tüm denemeler başarısız olursa mesaj **dead letter topic**'e gider ve aktarım durumu ekranında
  "başarısız" görünür; kullanıcı "yeniden dene" diyebilir.

## Sonuçlar
- ➕ Gerçek bir dış sisteme olan dayanıklılık ihtiyacı küçük ve kontrollü bir modülde gösterilir.
- ➕ Program değişimi tek adapter işidir.
- ➖ Simülatör gerçek sistemin tüm alan eşlemelerini (hesap planı kodları vb.) içermez; bilerek kapsam dışı.

## Uygulamada netleşenler (aşama 6b, 2026-12-19)
- **Katmanların sırası:** `Retry → CircuitBreaker → TimeLimiter → dış sistem`. Her deneme devre kesiciden geçer, yani
  tekrarlar da hata oranına sayılır; zaman aşımı da bir hatadır. Devre açıkken (`CallNotPermittedException`) yeniden
  denenmez.
- **Ayarlar:** süre sınırı 3 sn; 3 deneme (0,5 sn, 1 sn bekleme); son 10 çağrının en az 5'i ölçülünce %50 hata
  oranında devre açılır, 30 sn açık kalır, sonra 2 deneme çağrısıyla yarı açık. `application.yml` →
  `resilience4j.*.instances.accountingExport`.
- **Dead letter topic yerine durum tablosu:** ilk taslakta "tüm denemeler başarısızsa mesaj DLT'ye" deniyordu.
  Uygulamada dış sistem hatası **mesajın hatası sayılmadı**: olay doğru okundu, sonuç `accounting_export` tablosuna
  "başarısız" olarak yazıldı ve kullanıcı ekrandan yeniden dener. İstisna Kafka'ya geri fırlatılsaydı Kafka'nın kendi
  yeniden denemesi (3 kez) Resilience4j'ninkiyle (3 kez) çarpışır, tek fatura için 9-12 dış çağrı olurdu. DLT, okunamayan
  (bozuk) mesajlar için yerinde duruyor.
- **Transaction yok:** aktarım dinleyicisi `@Transactional` değil. Dış sistemi saniyelerce beklerken veritabanı bağlantısı
  tutulmaz; durum tablosu üç kısa adımda yazılır (başladı → aktarıldı/başarısız).
- **İdempotency iki tarafta:** bizim tarafta fatura başına tek durum satırı ("aktarıldı" ise ikinci olay hiçbir şey yapmaz);
  dış sistem tarafında fatura kimliği anahtar (simülatör aynı faturaya aynı dış numarayı döner). Olay ile kullanıcının
  "yeniden dene"si aynı anda çalışsa bile çift kayıt oluşmaz.
- **Simülatör canlı ayarlanır:** platform yöneticisi Muhasebe Aktarımı ekranından hata oranını, yanıt vermeme oranını ve
  gecikmeyi değiştirip devrenin açılıp kapanmasını izleyebilir.
- **Sanal thread:** `TimeLimiter` bir `CompletableFuture` ister; dış çağrı sanal thread'de çalışır, bekleme platform
  thread'i tüketmez.
