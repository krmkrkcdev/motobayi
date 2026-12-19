package com.motobayi.reporting.adapter.in.web;

import com.motobayi.identity.api.CurrentUser;
import com.motobayi.identity.api.CurrentUserProvider;
import com.motobayi.reporting.application.ReportScope;
import com.motobayi.reporting.application.ReportService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Rapor uç noktaları. Hepsi {@code REPORTS:VIEW} ister; kapsam (hangi bayinin verisi) oturumdaki organizasyondan gelir,
 * istekten değil: bayi başka bayinin raporunu parametreyle isteyemez.
 */
@RestController
@RequestMapping("/api/v1/reports")
@PreAuthorize("hasAuthority('REPORTS:VIEW')")
class ReportController {

    private final ReportService reports;
    private final CurrentUserProvider currentUser;

    ReportController(ReportService reports, CurrentUserProvider currentUser) {
        this.reports = reports;
        this.currentUser = currentUser;
    }

    private ReportScope scope() {
        CurrentUser u = currentUser.current();
        return new ReportScope(u.organizationType(), u.organizationId(), u.linkedOrganizationIds());
    }

    @GetMapping("/work-orders")
    ReportService.WorkOrders workOrders() {
        return reports.workOrders(scope());
    }

    @GetMapping("/warranty")
    ReportService.Warranty warranty(@RequestParam(defaultValue = "12") int months) {
        return reports.warranty(scope(), months);
    }

    @GetMapping("/stock")
    ReportService.Stock stock() {
        return reports.stock(scope());
    }

    @GetMapping("/turnover")
    ReportService.Turnover turnover(@RequestParam(defaultValue = "12") int months) {
        return reports.turnover(scope(), months);
    }

    @GetMapping("/service")
    ReportService.ServiceEfficiency service(@RequestParam(defaultValue = "12") int months) {
        return reports.service(scope(), months);
    }

    @PostMapping("/refresh")
    Map<String, Object> refresh() {
        boolean done = reports.refresh(scope());
        return Map.of("refreshed", done, "refreshedAt", String.valueOf(reports.freshness().refreshedAt()));
    }
}
