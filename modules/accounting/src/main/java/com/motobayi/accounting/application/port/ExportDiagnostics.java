package com.motobayi.accounting.application.port;

import java.time.Duration;

/**
 * Aktarım katmanının canlı durumu (devre kesici) ve simülatör ayarları. Ekranda gösterilir; ayarları yalnızca platform
 * değiştirir. Gerçek bir dış sistem adapter'ında simülatör ayarı olmaz ({@link #simulator()} null döner).
 */
public interface ExportDiagnostics {

    record Circuit(String state, float failureRate, int bufferedCalls, int failedCalls, long notPermittedCalls) {
    }

    record Simulator(Duration minLatency, Duration maxLatency, double errorRate, double slowRate, Duration slowLatency,
                     int externalCalls) {
    }

    record Limits(Duration timeout, int maxAttempts, float failureRateThreshold, Duration waitInOpenState) {
    }

    Circuit circuit();

    Limits limits();

    Simulator simulator();

    void configureSimulator(Duration minLatency, Duration maxLatency, double errorRate, double slowRate);

    /** Devreyi elle kapatır (gösteri ve acil durum için). */
    void resetCircuit();
}
