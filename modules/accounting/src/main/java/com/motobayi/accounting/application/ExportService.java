package com.motobayi.accounting.application;

import com.motobayi.accounting.api.AccountingEvents;
import com.motobayi.accounting.application.port.AccountingExportPort;
import com.motobayi.accounting.application.port.ExportDiagnostics;
import com.motobayi.accounting.application.port.ExportRepository;
import com.motobayi.accounting.application.port.ExportRepository.Export;
import com.motobayi.accounting.application.port.ExportRepository.Summary;
import com.motobayi.accounting.domain.AccountingScope;
import com.motobayi.accounting.domain.ExportStatus;
import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.ForbiddenException;
import com.motobayi.shared.domain.NotFoundException;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;

/**
 * Kesilen faturayı dış muhasebe programına aktarır.
 *
 * <p>Bilerek {@code @Transactional} değil: dış sistem saniyelerce yanıt vermeyebilir; o sürede veritabanı bağlantısı ve
 * kilit tutulmamalı. Durum tablosu üç kısa adımda yazılır: "başladı" → (dış çağrı) → "aktarıldı" ya da "başarısız".
 *
 * <p>Dış sistem hatası mesajın hatası değildir: olay doğru işlendi, sonuç "başarısız" olarak kaydedildi. Bu yüzden
 * istisna Kafka'ya geri fırlatılmaz (fırlatılsaydı Kafka'nın kendi yeniden denemesi Resilience4j'ninkiyle çarpışırdı).
 * Dead letter topic, okunamayan (bozuk) mesajlar için kalır.
 */
@Service
public class ExportService {

    private static final Logger log = LoggerFactory.getLogger(ExportService.class);

    private final ExportRepository exports;
    private final AccountingExportPort port;
    private final ExportDiagnostics diagnostics;
    private final AccountService accounts;
    private final JsonMapper json;
    private final Clock clock;

    public ExportService(ExportRepository exports, AccountingExportPort port, ExportDiagnostics diagnostics, AccountService accounts,
                         JsonMapper json, Clock clock) {
        this.exports = exports;
        this.port = port;
        this.diagnostics = diagnostics;
        this.accounts = accounts;
        this.json = json;
        this.clock = clock;
    }

    public record Listed(Summary summary, String ownerName) {
    }

    /** Ekranın üst bölümü: durum sayıları, devre kesici ve sınırlar; simülatör ayarları yalnızca platforma. */
    public record Status(Map<ExportStatus, Long> counts, ExportDiagnostics.Circuit circuit, ExportDiagnostics.Limits limits,
                         ExportDiagnostics.Simulator simulator) {
    }

    /** Olaydan: daha önce aktarılmışsa hiçbir şey yapmaz (idempotent). */
    public Export onIssued(AccountingEvents.InvoiceIssued invoice) {
        Export existing = exports.find(invoice.invoiceId()).orElse(null);
        if (existing != null && existing.status() == ExportStatus.EXPORTED) {
            return existing;
        }
        return run(invoice);
    }

    /** Kullanıcının "yeniden dene"si: yalnızca kendi defterindeki, başarısız aktarım. */
    public Export retry(AccountingScope scope, UUID invoiceId) {
        Export e = exports.find(invoiceId).orElseThrow(() -> new NotFoundException("export", invoiceId));
        scope.requireOwner(e.ownerId());
        if (e.status() == ExportStatus.EXPORTED) {
            throw new DomainException("export.already-exported", "Bu fatura zaten aktarıldı");
        }
        return run(json.readValue(e.payload(), AccountingEvents.InvoiceIssued.class));
    }

    public PageResult<Listed> list(AccountingScope scope, ExportStatus status, String text, PageQuery page) {
        PageResult<Summary> result = exports.search(scope.ownerFilter(), status, text, page);
        Map<UUID, String> names = accounts.names(result.content().stream().map(s -> s.export().ownerId()).distinct().toList());
        return result.map(s -> new Listed(s, names.get(s.export().ownerId())));
    }

    public Export get(AccountingScope scope, UUID invoiceId) {
        Export e = exports.find(invoiceId).orElseThrow(() -> new NotFoundException("export", invoiceId));
        scope.requireCanView(e.ownerId());
        return e;
    }

    public Status status(AccountingScope scope) {
        return new Status(exports.counts(scope.ownerFilter()), diagnostics.circuit(), diagnostics.limits(),
                scope.platform() ? diagnostics.simulator() : null);
    }

    public Status configureSimulator(AccountingScope scope, Duration minLatency, Duration maxLatency, double errorRate, double slowRate) {
        requirePlatform(scope);
        try {
            diagnostics.configureSimulator(minLatency, maxLatency, errorRate, slowRate);
        } catch (IllegalArgumentException e) {
            throw new DomainException("export.invalid-simulator", e.getMessage());
        }
        return status(scope);
    }

    public Status resetCircuit(AccountingScope scope) {
        requirePlatform(scope);
        diagnostics.resetCircuit();
        return status(scope);
    }

    private static void requirePlatform(AccountingScope scope) {
        if (!scope.platform()) {
            throw new ForbiddenException("export.platform-only", "Simülatör ve devre ayarlarını yalnızca platform yöneticisi değiştirir");
        }
    }

    private Export run(AccountingEvents.InvoiceIssued invoice) {
        exports.start(invoice.invoiceId(), invoice.ownerId(), invoice.number(), json.writeValueAsString(invoice), clock.instant());
        try {
            String ref = port.export(invoice);
            exports.markExported(invoice.invoiceId(), ref, clock.instant());
        } catch (AccountingExportPort.ExportFailedException ex) {
            log.warn("Fatura {} aktarılamadı: {}", invoice.number(), ex.getMessage());
            exports.markFailed(invoice.invoiceId(), ex.getMessage(), clock.instant());
        }
        return exports.find(invoice.invoiceId()).orElseThrow();
    }
}
