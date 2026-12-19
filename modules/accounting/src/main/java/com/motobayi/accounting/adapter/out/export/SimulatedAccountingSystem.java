package com.motobayi.accounting.adapter.out.export;

import com.motobayi.accounting.api.AccountingEvents;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Dış muhasebe programının taklidi. Gerçek bir programın kötü günlerini üretir: değişken gecikme, ara sıra hata,
 * ara sıra hiç yanıt vermeme (çok uzun gecikme). Ayarlar çalışırken değiştirilebilir (Muhasebe Aktarımı ekranı,
 * yalnızca platform), böylece devre kesicinin açılıp kapanması canlı izlenebilir.
 *
 * <p>Dış sistemin kendisi de idempotent davranır: aynı fatura kimliğiyle ikinci istek yeni kayıt açmaz, ilk
 * numarayı döner. Gerçek entegrasyonlarda bu "idempotency key" başlığıyla yapılır.
 */
@Component
public class SimulatedAccountingSystem {

    /** @param errorRate  0-1: isteğin "503" ile reddedilme olasılığı
     *  @param slowRate   0-1: isteğin {@code slowLatency} kadar sürme (zaman aşımına düşme) olasılığı */
    public record Settings(Duration minLatency, Duration maxLatency, double errorRate, double slowRate, Duration slowLatency) {
        public Settings {
            if (errorRate < 0 || errorRate > 1 || slowRate < 0 || slowRate > 1) {
                throw new IllegalArgumentException("Oranlar 0 ile 1 arasında olmalı");
            }
            if (minLatency.isNegative() || maxLatency.compareTo(minLatency) < 0) {
                throw new IllegalArgumentException("Gecikme aralığı geçersiz");
            }
        }
    }

    /** Dış sistemin "geçici olarak hizmet veremiyorum" yanıtı. */
    public static class OutageException extends RuntimeException {
        public OutageException(String message) {
            super(message);
        }
    }

    private final AtomicReference<Settings> settings;
    private final Map<UUID, String> received = new ConcurrentHashMap<>();
    private final AtomicInteger sequence = new AtomicInteger();
    private final AtomicInteger calls = new AtomicInteger();

    public SimulatedAccountingSystem(
            @Value("${motobayi.accounting.export.simulator.min-latency:100ms}") Duration minLatency,
            @Value("${motobayi.accounting.export.simulator.max-latency:600ms}") Duration maxLatency,
            @Value("${motobayi.accounting.export.simulator.error-rate:0.1}") double errorRate,
            @Value("${motobayi.accounting.export.simulator.slow-rate:0.05}") double slowRate,
            @Value("${motobayi.accounting.export.simulator.slow-latency:5s}") Duration slowLatency) {
        this.settings = new AtomicReference<>(new Settings(minLatency, maxLatency, errorRate, slowRate, slowLatency));
    }

    public Settings settings() {
        return settings.get();
    }

    public void configure(Settings s) {
        settings.set(s);
    }

    /** Dış sisteme ulaşan istek sayısı (testlerde ve ekranda: devre açıkken artmaz). */
    public int calls() {
        return calls.get();
    }

    /** Faturayı "kaydeder" ve dış sistemdeki belge numarasını döner. */
    public String receive(AccountingEvents.InvoiceIssued invoice) {
        calls.incrementAndGet();
        Settings s = settings.get();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        if (random.nextDouble() < s.slowRate()) {
            sleep(s.slowLatency());
        } else {
            long min = s.minLatency().toMillis();
            long max = s.maxLatency().toMillis();
            sleep(Duration.ofMillis(max > min ? random.nextLong(min, max + 1) : min));
        }
        if (random.nextDouble() < s.errorRate()) {
            throw new OutageException("Muhasebe programı geçici olarak yanıt veremiyor (503)");
        }
        return received.computeIfAbsent(invoice.invoiceId(), id -> "EXT-%07d".formatted(sequence.incrementAndGet()));
    }

    private static void sleep(Duration d) {
        try {
            Thread.sleep(d);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
