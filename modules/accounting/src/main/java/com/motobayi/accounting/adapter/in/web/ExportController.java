package com.motobayi.accounting.adapter.in.web;

import com.motobayi.accounting.application.ExportService;
import com.motobayi.accounting.application.port.ExportDiagnostics;
import com.motobayi.accounting.application.port.ExportRepository.Export;
import com.motobayi.accounting.domain.ExportStatus;
import com.motobayi.identity.api.CurrentUserProvider;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static com.motobayi.accounting.adapter.in.web.AccountingControllers.scope;

/** Dış muhasebe aktarım durumu (ADR-0006). Yetki: ACCOUNTING_EXPORTS (VIEW okur, EDIT yeniden dener). */
@RestController
@RequestMapping("/api/v1/accounting/exports")
class ExportController {

    record ExportDto(UUID invoiceId, UUID ownerId, String ownerName, String invoiceNumber, String invoiceType, String counterpartyName,
                     BigDecimal gross, ExportStatus status, int attempts, String lastError, String externalRef, Instant createdAt,
                     Instant updatedAt, Instant exportedAt) {
        static ExportDto of(ExportService.Listed l) {
            Export e = l.summary().export();
            return new ExportDto(e.invoiceId(), e.ownerId(), l.ownerName(), e.invoiceNumber(), l.summary().invoiceType(),
                    l.summary().counterpartyName(), l.summary().gross().amount(), e.status(), e.attempts(), e.lastError(),
                    e.externalRef(), e.createdAt(), e.updatedAt(), e.exportedAt());
        }

        static ExportDto of(Export e) {
            return new ExportDto(e.invoiceId(), e.ownerId(), null, e.invoiceNumber(), null, null, null, e.status(), e.attempts(),
                    e.lastError(), e.externalRef(), e.createdAt(), e.updatedAt(), e.exportedAt());
        }
    }

    record SimulatorDto(long minLatencyMs, long maxLatencyMs, double errorRate, double slowRate, long slowLatencyMs, int externalCalls) {
    }

    record StatusDto(Map<ExportStatus, Long> counts, ExportDiagnostics.Circuit circuit, long timeoutMs, int maxAttempts,
                     float failureRateThreshold, long waitInOpenStateMs, SimulatorDto simulator) {
        static StatusDto of(ExportService.Status s) {
            ExportDiagnostics.Simulator sim = s.simulator();
            return new StatusDto(s.counts(), s.circuit(), s.limits().timeout().toMillis(), s.limits().maxAttempts(),
                    s.limits().failureRateThreshold(), s.limits().waitInOpenState().toMillis(),
                    sim == null ? null : new SimulatorDto(sim.minLatency().toMillis(), sim.maxLatency().toMillis(), sim.errorRate(),
                            sim.slowRate(), sim.slowLatency().toMillis(), sim.externalCalls()));
        }
    }

    record SimulatorRequest(@Min(0) @Max(10_000) long minLatencyMs, @Min(0) @Max(10_000) long maxLatencyMs,
                            @DecimalMin("0") @DecimalMax("1") double errorRate, @DecimalMin("0") @DecimalMax("1") double slowRate) {
    }

    private final ExportService exports;
    private final CurrentUserProvider currentUser;

    ExportController(ExportService exports, CurrentUserProvider currentUser) {
        this.exports = exports;
        this.currentUser = currentUser;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('ACCOUNTING_EXPORTS:VIEW')")
    PageResponse<ExportDto> list(@RequestParam(required = false) ExportStatus status, @RequestParam(required = false) String q,
                                 @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(exports.list(scope(currentUser.current()), status, q, new PageQuery(page, size)), ExportDto::of);
    }

    @GetMapping("/status")
    @PreAuthorize("hasAuthority('ACCOUNTING_EXPORTS:VIEW')")
    StatusDto status() {
        return StatusDto.of(exports.status(scope(currentUser.current())));
    }

    @GetMapping("/{invoiceId}")
    @PreAuthorize("hasAuthority('ACCOUNTING_EXPORTS:VIEW')")
    ExportDto get(@PathVariable UUID invoiceId) {
        return ExportDto.of(exports.get(scope(currentUser.current()), invoiceId));
    }

    /** Başarısız aktarımı yeniden dener. İstek, dayanıklılık katmanının sonucu belli olana kadar sürer. */
    @PostMapping("/{invoiceId}/retry")
    @PreAuthorize("hasAuthority('ACCOUNTING_EXPORTS:EDIT')")
    ExportDto retry(@PathVariable UUID invoiceId) {
        return ExportDto.of(exports.retry(scope(currentUser.current()), invoiceId));
    }

    @PutMapping("/simulator")
    @PreAuthorize("hasAuthority('ACCOUNTING_EXPORTS:EDIT')")
    StatusDto configure(@Valid @RequestBody SimulatorRequest r) {
        return StatusDto.of(exports.configureSimulator(scope(currentUser.current()), Duration.ofMillis(r.minLatencyMs()),
                Duration.ofMillis(r.maxLatencyMs()), r.errorRate(), r.slowRate()));
    }

    @PostMapping("/circuit/reset")
    @PreAuthorize("hasAuthority('ACCOUNTING_EXPORTS:EDIT')")
    StatusDto resetCircuit() {
        return StatusDto.of(exports.resetCircuit(scope(currentUser.current())));
    }
}
