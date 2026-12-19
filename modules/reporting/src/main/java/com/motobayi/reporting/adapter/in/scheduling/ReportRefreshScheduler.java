package com.motobayi.reporting.adapter.in.scheduling;

import com.motobayi.reporting.application.port.ReportQueries;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Okuma modellerini düzenli yeniler. Açılışta da yenilenir: Flyway seed'leri görünümler oluşturulduktan sonra
 * yüklendiği için ilk durumları boş olabilir.
 *
 * <p>Raporlar en çok {@code refresh-interval} kadar eskidir; ekranda "veriler ... itibarıyla" yazar.
 */
@Component
@EnableScheduling
class ReportRefreshScheduler {

    private static final Logger log = LoggerFactory.getLogger(ReportRefreshScheduler.class);

    private final ReportQueries queries;

    ReportRefreshScheduler(ReportQueries queries) {
        this.queries = queries;
    }

    @EventListener(ApplicationReadyEvent.class)
    void onStartup() {
        refresh();
    }

    @Scheduled(fixedDelayString = "${motobayi.reporting.refresh-interval:PT5M}",
            initialDelayString = "${motobayi.reporting.refresh-interval:PT5M}")
    void refresh() {
        try {
            if (!queries.refresh()) log.debug("Rapor yenilemesi atlandı: başka bir örnek yeniliyor");
        } catch (RuntimeException e) {
            // Bir sonraki turda yeniden denenir; eski rapor verisi yerinde kalır.
            log.warn("Rapor görünümleri yenilenemedi: {}", e.getMessage());
        }
    }
}
