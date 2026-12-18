package com.motobayi.catalog.adapter.in.web;

import com.motobayi.catalog.adapter.in.web.Dtos.BrandDto;
import com.motobayi.catalog.adapter.in.web.Dtos.CreateBrandRequest;
import com.motobayi.catalog.adapter.in.web.Dtos.CreateModelRequest;
import com.motobayi.catalog.adapter.in.web.Dtos.CreatePartGroupRequest;
import com.motobayi.catalog.adapter.in.web.Dtos.ModelDto;
import com.motobayi.catalog.adapter.in.web.Dtos.PartGroupDto;
import com.motobayi.catalog.adapter.in.web.Dtos.UpdateBrandRequest;
import com.motobayi.catalog.adapter.in.web.Dtos.UpdateModelRequest;
import com.motobayi.catalog.application.ModelCatalogService;
import com.motobayi.catalog.application.Views.BrandView;
import com.motobayi.catalog.application.Views.DistributorView;
import com.motobayi.identity.api.CurrentUserProvider;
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
import java.util.UUID;

/**
 * Distribütör, marka, model ve parça grubu listeleri tüm katalog ekranlarında filtre olarak kullanılır;
 * bu yüzden okuma için herhangi bir katalog sayfasını görme yetkisi yeterlidir.
 */
@RestController
@RequestMapping("/api/v1/catalog")
class ModelCatalogController {

    static final String ANY_CATALOG_VIEW =
            "hasAnyAuthority('CATALOG_PARTS:VIEW', 'CATALOG_MODELS:VIEW', 'CATALOG_LABOR:VIEW', 'CATALOG_WARRANTY_RULES:VIEW')";

    private final ModelCatalogService catalog;
    private final CurrentUserProvider currentUser;

    ModelCatalogController(ModelCatalogService catalog, CurrentUserProvider currentUser) {
        this.catalog = catalog;
        this.currentUser = currentUser;
    }

    @GetMapping("/distributors")
    @PreAuthorize(ANY_CATALOG_VIEW)
    List<DistributorView> distributors() {
        return catalog.distributors(scope());
    }

    @GetMapping("/brands")
    @PreAuthorize(ANY_CATALOG_VIEW)
    List<BrandDto> brands(@RequestParam(required = false) UUID distributorId) {
        return catalog.brands(scope(), distributorId).stream().map(BrandDto::of).toList();
    }

    @PostMapping("/brands")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CATALOG_MODELS:EDIT')")
    BrandDto createBrand(@Valid @RequestBody CreateBrandRequest r) {
        return BrandDto.of(catalog.createBrand(scope(), r.code(), r.name()));
    }

    @PutMapping("/brands/{id}")
    @PreAuthorize("hasAuthority('CATALOG_MODELS:EDIT')")
    BrandDto updateBrand(@PathVariable UUID id, @Valid @RequestBody UpdateBrandRequest r) {
        return BrandDto.of(new BrandView(catalog.updateBrand(scope(), id, r.version(), r.name(), r.active()), List.of()));
    }

    @PostMapping("/models")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CATALOG_MODELS:EDIT')")
    ModelDto createModel(@Valid @RequestBody CreateModelRequest r) {
        return ModelDto.of(catalog.createModel(scope(), r.brandId(), r.code(), r.name(), r.category(), r.engineCc()));
    }

    @PutMapping("/models/{id}")
    @PreAuthorize("hasAuthority('CATALOG_MODELS:EDIT')")
    ModelDto updateModel(@PathVariable UUID id, @Valid @RequestBody UpdateModelRequest r) {
        return ModelDto.of(catalog.updateModel(scope(), id, r.version(), r.name(), r.category(), r.engineCc(), r.active()));
    }

    @GetMapping("/part-groups")
    @PreAuthorize(ANY_CATALOG_VIEW)
    List<PartGroupDto> partGroups(@RequestParam(required = false) UUID distributorId) {
        return catalog.partGroups(scope(), distributorId).stream().map(PartGroupDto::of).toList();
    }

    @PostMapping("/part-groups")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CATALOG_PARTS:EDIT')")
    PartGroupDto createPartGroup(@Valid @RequestBody CreatePartGroupRequest r) {
        return PartGroupDto.of(catalog.createPartGroup(scope(), r.code(), r.name()));
    }

    private com.motobayi.catalog.domain.CatalogScope scope() {
        return Scopes.of(currentUser.current());
    }
}
