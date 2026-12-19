package com.motobayi.catalog.adapter.in.web;

import com.motobayi.catalog.adapter.in.web.Dtos.CreateWarrantyRuleRequest;
import com.motobayi.catalog.adapter.in.web.Dtos.PolicyDto;
import com.motobayi.catalog.adapter.in.web.Dtos.UpdatePolicyRequest;
import com.motobayi.catalog.adapter.in.web.Dtos.UpdateWarrantyRuleRequest;
import com.motobayi.catalog.adapter.in.web.Dtos.WarrantyDecisionDto;
import com.motobayi.catalog.adapter.in.web.Dtos.WarrantyRuleDto;
import com.motobayi.catalog.application.PolicyService;
import com.motobayi.catalog.application.WarrantyRuleService;
import com.motobayi.catalog.domain.CatalogScope;
import com.motobayi.identity.api.CurrentUserProvider;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Garanti kuralları ve distribütörün servis politikası (aynı ekranda yönetilir). */
@RestController
@RequestMapping("/api/v1/catalog")
class WarrantyRuleController {

    private final WarrantyRuleService rules;
    private final PolicyService policies;
    private final CurrentUserProvider currentUser;

    WarrantyRuleController(WarrantyRuleService rules, PolicyService policies, CurrentUserProvider currentUser) {
        this.rules = rules;
        this.policies = policies;
        this.currentUser = currentUser;
    }

    @GetMapping("/warranty-rules")
    @PreAuthorize("hasAuthority('CATALOG_WARRANTY_RULES:VIEW')")
    List<WarrantyRuleDto> rules(@RequestParam UUID modelId) {
        return rules.rules(scope(), modelId).stream().map(WarrantyRuleDto::of).toList();
    }

    @PostMapping("/warranty-rules")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CATALOG_WARRANTY_RULES:EDIT')")
    WarrantyRuleDto create(@Valid @RequestBody CreateWarrantyRuleRequest r) {
        return WarrantyRuleDto.of(rules.create(scope(), r.modelId(), r.partGroupId(), r.months(), r.maxKm()));
    }

    @PutMapping("/warranty-rules/{id}")
    @PreAuthorize("hasAuthority('CATALOG_WARRANTY_RULES:EDIT')")
    WarrantyRuleDto update(@PathVariable UUID id, @Valid @RequestBody UpdateWarrantyRuleRequest r) {
        return WarrantyRuleDto.of(rules.update(scope(), id, r.version(), r.months(), r.maxKm()));
    }

    @DeleteMapping("/warranty-rules/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('CATALOG_WARRANTY_RULES:EDIT')")
    void delete(@PathVariable UUID id) {
        rules.delete(scope(), id);
    }

    /** Servis danışmanı da kullanır: "bu araç bu parça için hâlâ garantide mi?" */
    @GetMapping("/warranty-check")
    @PreAuthorize("hasAnyAuthority('CATALOG_WARRANTY_RULES:VIEW', 'SERVICE_WORK_ORDERS:VIEW')")
    WarrantyDecisionDto check(@RequestParam UUID modelId, @RequestParam(required = false) UUID partGroupId,
                              @RequestParam LocalDate saleDate, @RequestParam LocalDate serviceDate, @RequestParam int km) {
        return WarrantyDecisionDto.of(rules.check(scope(), modelId, partGroupId, saleDate, serviceDate, km));
    }

    @GetMapping("/policy")
    @PreAuthorize("hasAnyAuthority('CATALOG_WARRANTY_RULES:VIEW', 'SERVICE_WORK_ORDERS:VIEW')")
    PolicyDto policy(@RequestParam(required = false) UUID distributorId) {
        return PolicyDto.of(policies.get(scope(), distributorId));
    }

    @PutMapping("/policy")
    @PreAuthorize("hasAuthority('CATALOG_WARRANTY_RULES:EDIT')")
    PolicyDto updatePolicy(@Valid @RequestBody UpdatePolicyRequest r) {
        return PolicyDto.of(policies.update(scope(), r.version(), r.preApprovalRequired(), r.photoPolicy(), r.laborVatRate(), r.claimSubmissionDays()));
    }

    private CatalogScope scope() {
        return Scopes.of(currentUser.current());
    }
}
