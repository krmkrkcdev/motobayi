package com.motobayi.identity.adapter.in.web;

import com.motobayi.identity.adapter.in.web.Dtos.CreateOrganizationRequest;
import com.motobayi.identity.adapter.in.web.Dtos.OrganizationDto;
import com.motobayi.identity.adapter.in.web.Dtos.ReplaceDistributorsRequest;
import com.motobayi.identity.api.CurrentUserProvider;
import com.motobayi.identity.application.OrganizationAdminService;
import com.motobayi.shared.domain.OrganizationType;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Organizasyonlar. Toplam sayı küçük (yaklaşık 80) olduğu için liste sayfalanmıyor;
 * ekran tüm listeyi alıp istemci tarafında filtreliyor. Kullanıcılar gibi büyüyen listeler sayfalanır.
 */
@RestController
@RequestMapping("/api/v1/admin/organizations")
class OrganizationAdminController {

    private final OrganizationAdminService organizations;
    private final CurrentUserProvider currentUser;

    OrganizationAdminController(OrganizationAdminService organizations, CurrentUserProvider currentUser) {
        this.organizations = organizations;
        this.currentUser = currentUser;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('ADMIN_ORGANIZATIONS:VIEW')")
    List<OrganizationDto> list(@RequestParam(required = false) OrganizationType type) {
        return organizations.list(Actors.of(currentUser.current()), type).stream().map(OrganizationDto::of).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('ADMIN_ORGANIZATIONS:EDIT')")
    OrganizationDto create(@Valid @RequestBody CreateOrganizationRequest r) {
        return OrganizationDto.of(organizations.create(Actors.of(currentUser.current()), r.type(), r.code(), r.name(),
                blankToNull(r.taxNumber()), r.city(), r.distributorIds() == null ? Set.of() : r.distributorIds()));
    }

    @PutMapping("/{dealerId}/distributors")
    @PreAuthorize("hasAuthority('ADMIN_ORGANIZATIONS:EDIT')")
    OrganizationDto replaceDistributors(@PathVariable UUID dealerId, @Valid @RequestBody ReplaceDistributorsRequest r) {
        return OrganizationDto.of(organizations.replaceDistributors(
                Actors.of(currentUser.current()), dealerId, r.distributorIds()));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }
}
