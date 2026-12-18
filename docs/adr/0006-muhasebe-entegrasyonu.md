# ADR-0006: Harici muhasebe aktarımı: adapter + simülatör + Resilience4j

- **Durum:** Kabul edildi (uygulama 6. aşamada)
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
