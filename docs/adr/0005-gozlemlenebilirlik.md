# ADR-0005: OpenTelemetry + Grafana LGTM ile gözlemlenebilirlik

- **Durum:** Kabul edildi
- **Tarih:** 2026-12-18

## Bağlam
Kafka üzerinden asenkron akışlar olacak (ör. fatura → ayna fatura → harici muhasebe aktarımı).
Bir işlemin hangi adımda takıldığını görmek için metrik, iz (trace) ve logların birbirine
bağlanması gerekiyor.

## Karar
- Uygulama Micrometer ile ölçer; metrik ve izleri **OTLP** protokolüyle gönderir.
- Geliştirmede tek konteyner **grafana/otel-lgtm** (OpenTelemetry Collector + Prometheus +
  Tempo + Loki + Grafana) kullanılır.
- Her log satırında `traceId`/`spanId` bulunur; sunucuda `LOG_FORMAT=ecs` ile JSON log üretilir.
- `/actuator/prometheus` ayrıca açıktır (doğrudan scrape eden ortamlar için).

## Sonuçlar
- ➕ Satıcıdan bağımsız standart (OTLP): arka uç Datadog/Elastic vb. ile değiştirilebilir, kod değişmez.
- ➕ Tek konteyner, yerelde düşük bellek ve basit kurulum.
- ➖ LGTM imajı üretim için değildir; üretimde bileşenler ayrı kurulur.
