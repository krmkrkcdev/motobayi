package com.motobayi.catalog.adapter.in.web;

import com.motobayi.catalog.adapter.in.web.Dtos.CreateLaborOperationRequest;
import com.motobayi.catalog.adapter.in.web.Dtos.CreateLaborRateRequest;
import com.motobayi.catalog.adapter.in.web.Dtos.LaborOperationDto;
import com.motobayi.catalog.adapter.in.web.Dtos.LaborQuoteDto;
import com.motobayi.catalog.adapter.in.web.Dtos.LaborRateDto;
import com.motobayi.catalog.adapter.in.web.Dtos.UpdateLaborOperationRequest;
import com.motobayi.catalog.application.LaborCatalogService;
import com.motobayi.catalog.application.Views.LaborRateView;
import com.motobayi.catalog.domain.CatalogScope;
import com.motobayi.identity.api.CurrentUserProvider;
import com.motobayi.shared.domain.Money;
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

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/catalog")
class LaborController {

    private final LaborCatalogService labor;
    private final CurrentUserProvider currentUser;

    LaborController(LaborCatalogService labor, CurrentUserProvider currentUser) {
        this.labor = labor;
        this.currentUser = currentUser;
    }

    @GetMapping("/labor-operations")
    @PreAuthorize("hasAuthority('CATALOG_LABOR:VIEW')")
    List<LaborOperationDto> operations(@RequestParam(required = false) UUID distributorId,
                                       @RequestParam(required = false) UUID modelId) {
        return labor.operations(scope(), distributorId, modelId).stream().map(LaborOperationDto::of).toList();
    }

    @PostMapping("/labor-operations")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CATALOG_LABOR:EDIT')")
    LaborOperationDto createOperation(@Valid @RequestBody CreateLaborOperationRequest r) {
        return LaborOperationDto.of(labor.createOperation(scope(), r.code(), r.name(), r.defaultHours()));
    }

    @PutMapping("/labor-operations/{id}")
    @PreAuthorize("hasAuthority('CATALOG_LABOR:EDIT')")
    LaborOperationDto updateOperation(@PathVariable UUID id, @Valid @RequestBody UpdateLaborOperationRequest r) {
        return LaborOperationDto.of(labor.updateOperation(scope(), id, r.version(), r.name(), r.defaultHours(),
                r.hoursByModel(), r.active()));
    }

    @GetMapping("/labor-rates")
    @PreAuthorize("hasAuthority('CATALOG_LABOR:VIEW')")
    List<LaborRateDto> rates(@RequestParam(required = false) UUID distributorId) {
        return labor.rates(scope(), distributorId).stream().map(LaborRateDto::of).toList();
    }

    @PostMapping("/labor-rates")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CATALOG_LABOR:EDIT')")
    LaborRateDto addRate(@Valid @RequestBody CreateLaborRateRequest r) {
        var rate = labor.addRate(scope(), r.dealerId(), Money.of(r.hourlyRate(), Money.TRY), r.validFrom());
        return LaborRateDto.of(new LaborRateView(rate, null));
    }

    /** Servis danışmanı iş emrine işçilik eklerken fiyatı buradan alır (4. aşamada iş emri modülü de kullanacak). */
    @GetMapping("/labor-quote")
    @PreAuthorize("hasAuthority('CATALOG_LABOR:VIEW')")
    LaborQuoteDto quote(@RequestParam UUID operationId, @RequestParam UUID modelId,
                        @RequestParam(required = false) UUID dealerId, @RequestParam(required = false) LocalDate date) {
        return LaborQuoteDto.of(labor.quote(scope(), operationId, modelId, dealerId, date));
    }

    private CatalogScope scope() {
        return Scopes.of(currentUser.current());
    }
}
