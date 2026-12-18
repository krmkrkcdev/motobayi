package com.motobayi.catalog.adapter.in.web;

import com.motobayi.catalog.adapter.in.web.Dtos.PartDto;
import com.motobayi.catalog.adapter.in.web.Dtos.PartRequest;
import com.motobayi.catalog.application.PartCatalogService;
import com.motobayi.catalog.domain.CatalogScope;
import com.motobayi.catalog.domain.Part.PartDetails;
import com.motobayi.identity.api.CurrentUserProvider;
import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.Money;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResponse;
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

import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/catalog/parts")
class PartController {

    private final PartCatalogService parts;
    private final CurrentUserProvider currentUser;

    PartController(PartCatalogService parts, CurrentUserProvider currentUser) {
        this.parts = parts;
        this.currentUser = currentUser;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('CATALOG_PARTS:VIEW')")
    PageResponse<PartDto> search(@RequestParam(required = false) String q,
                                 @RequestParam(required = false) UUID distributorId,
                                 @RequestParam(required = false) UUID groupId,
                                 @RequestParam(required = false) UUID modelId,
                                 @RequestParam(required = false) Boolean active,
                                 @RequestParam(defaultValue = "0") int page,
                                 @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(parts.search(scope(), q, distributorId, groupId, modelId, active, new PageQuery(page, size)),
                PartDto::of);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('CATALOG_PARTS:VIEW')")
    PartDto get(@PathVariable UUID id) {
        return PartDto.of(parts.get(scope(), id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CATALOG_PARTS:EDIT')")
    PartDto create(@Valid @RequestBody PartRequest r) {
        return PartDto.of(parts.create(scope(), r.code(), details(r)));
    }

    /** Kod değiştirilemez (stok ve faturalarda referans olarak kullanılır); gövdedeki kod yok sayılır. */
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('CATALOG_PARTS:EDIT')")
    PartDto update(@PathVariable UUID id, @Valid @RequestBody PartRequest r) {
        if (r.version() == null) {
            throw new DomainException("request.version-required", "Güncellemede sürüm (version) zorunlu");
        }
        return PartDto.of(parts.update(scope(), id, r.version(), details(r)));
    }

    private static PartDetails details(PartRequest r) {
        return new PartDetails(r.name(), r.partGroupId(), r.unit(), Money.of(r.listPrice(), Money.TRY), r.vatRate(),
                r.universal(), r.fitModelIds() == null ? Set.of() : r.fitModelIds(), r.active());
    }

    private CatalogScope scope() {
        return Scopes.of(currentUser.current());
    }
}
