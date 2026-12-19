package com.motobayi.warranty.adapter.in.web;

import com.motobayi.identity.api.CurrentUser;
import com.motobayi.identity.api.CurrentUserProvider;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResponse;
import com.motobayi.warranty.adapter.in.web.Dtos.ClaimDto;
import com.motobayi.warranty.adapter.in.web.Dtos.ClaimSummaryDto;
import com.motobayi.warranty.adapter.in.web.Dtos.DecisionRequest;
import com.motobayi.warranty.adapter.in.web.Dtos.SubmitRequest;
import com.motobayi.warranty.adapter.in.web.Dtos.TextRequest;
import com.motobayi.warranty.application.WarrantyClaimService;
import com.motobayi.warranty.application.WarrantyClaimService.LineDecision;
import com.motobayi.warranty.domain.ClaimStatus;
import com.motobayi.warranty.domain.WarrantyScope;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Garanti başvuruları. Yetkiler WARRANTY_CLAIMS sayfasından gelir: bayi EDIT (gönder, yanıtla),
 * distribütör APPROVE (ek bilgi iste, karar ver). Kurum kuralı (hangi başvuru kimin) servis katmanında.
 */
@RestController
@RequestMapping("/api/v1/warranty/claims")
class WarrantyClaimController {

    private final WarrantyClaimService claims;
    private final CurrentUserProvider currentUser;

    WarrantyClaimController(WarrantyClaimService claims, CurrentUserProvider currentUser) {
        this.claims = claims;
        this.currentUser = currentUser;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('WARRANTY_CLAIMS:VIEW')")
    PageResponse<ClaimSummaryDto> list(@RequestParam(required = false) List<ClaimStatus> status,
                                       @RequestParam(required = false) String q,
                                       @RequestParam(required = false) UUID workOrderId,
                                       @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(claims.list(scope(user()), status == null ? List.of() : status, q, workOrderId, new PageQuery(page, size)),
                ClaimSummaryDto::of);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('WARRANTY_CLAIMS:VIEW')")
    ClaimDto get(@PathVariable UUID id) {
        return ClaimDto.of(claims.get(scope(user()), id));
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize("hasAuthority('WARRANTY_CLAIMS:EDIT')")
    ClaimDto submit(@PathVariable UUID id, @Valid @RequestBody SubmitRequest r) {
        CurrentUser u = user();
        return ClaimDto.of(claims.submit(scope(u), u.userId(), u.fullName(), id, r.version(), r.note()));
    }

    @PostMapping("/{id}/respond")
    @PreAuthorize("hasAuthority('WARRANTY_CLAIMS:EDIT')")
    ClaimDto respond(@PathVariable UUID id, @Valid @RequestBody TextRequest r) {
        CurrentUser u = user();
        return ClaimDto.of(claims.respond(scope(u), u.userId(), u.fullName(), id, r.version(), r.text()));
    }

    @PostMapping("/{id}/request-info")
    @PreAuthorize("hasAuthority('WARRANTY_CLAIMS:APPROVE')")
    ClaimDto requestInfo(@PathVariable UUID id, @Valid @RequestBody TextRequest r) {
        CurrentUser u = user();
        return ClaimDto.of(claims.requestInfo(scope(u), u.userId(), u.fullName(), id, r.version(), r.text()));
    }

    @PostMapping("/{id}/decision")
    @PreAuthorize("hasAuthority('WARRANTY_CLAIMS:APPROVE')")
    ClaimDto decide(@PathVariable UUID id, @Valid @RequestBody DecisionRequest r) {
        CurrentUser u = user();
        List<LineDecision> lines = r.lines().stream()
                .map(l -> new LineDecision(l.lineId(), l.decision(), l.approvedAmount(), l.note())).toList();
        return ClaimDto.of(claims.decide(scope(u), u.userId(), u.fullName(), id, r.version(), lines, r.note()));
    }

    private CurrentUser user() {
        return currentUser.current();
    }

    private static WarrantyScope scope(CurrentUser u) {
        return new WarrantyScope(u.organizationType(), u.organizationId(), u.linkedOrganizationIds());
    }
}
