package com.motobayi.service.adapter.in.web;

import com.motobayi.identity.api.CurrentUserProvider;
import com.motobayi.service.adapter.in.web.Dtos.CustomerDto;
import com.motobayi.service.adapter.in.web.Dtos.CustomerRequest;
import com.motobayi.service.adapter.in.web.Dtos.ModelDto;
import com.motobayi.service.adapter.in.web.Dtos.RegisterVehicleRequest;
import com.motobayi.service.adapter.in.web.Dtos.VehicleDto;
import com.motobayi.service.application.CustomerService;
import com.motobayi.service.application.VehicleService;
import com.motobayi.service.domain.ServiceScope;
import com.motobayi.shared.domain.DomainException;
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

import java.util.List;
import java.util.UUID;

/** Araç ve müşteri: iş emri açmanın ön adımları. */
@RestController
@RequestMapping("/api/v1/service")
class VehicleController {

    private final VehicleService vehicles;
    private final CustomerService customers;
    private final CurrentUserProvider currentUser;

    VehicleController(VehicleService vehicles, CustomerService customers, CurrentUserProvider currentUser) {
        this.vehicles = vehicles;
        this.customers = customers;
        this.currentUser = currentUser;
    }

    @GetMapping("/vehicles/by-vin/{vin}")
    @PreAuthorize("hasAuthority('SERVICE_WORK_ORDERS:VIEW')")
    VehicleDto byVin(@PathVariable String vin) {
        return VehicleDto.of(vehicles.findByVin(scope(), vin));
    }

    @PostMapping("/vehicles")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('SERVICE_WORK_ORDERS:EDIT')")
    VehicleDto register(@Valid @RequestBody RegisterVehicleRequest r) {
        return VehicleDto.of(vehicles.register(scope(), r.vin(), r.modelId(), r.plate(), r.warrantyStart(), r.km()));
    }

    @GetMapping("/vehicle-models")
    @PreAuthorize("hasAuthority('SERVICE_WORK_ORDERS:VIEW')")
    List<ModelDto> models() {
        return vehicles.models(scope()).stream().map(ModelDto::of).toList();
    }

    @GetMapping("/customers")
    @PreAuthorize("hasAuthority('SERVICE_WORK_ORDERS:VIEW')")
    PageResponse<CustomerDto> customers(@RequestParam(required = false) String q,
                                        @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(customers.search(scope(), q, new PageQuery(page, size)), CustomerDto::of);
    }

    @PostMapping("/customers")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('SERVICE_WORK_ORDERS:EDIT')")
    CustomerDto createCustomer(@Valid @RequestBody CustomerRequest r) {
        return CustomerDto.of(customers.create(scope(), r.fullName(), r.phone(), r.email()));
    }

    @PutMapping("/customers/{id}")
    @PreAuthorize("hasAuthority('SERVICE_WORK_ORDERS:EDIT')")
    CustomerDto updateCustomer(@PathVariable UUID id, @Valid @RequestBody CustomerRequest r) {
        if (r.version() == null) {
            throw new DomainException("request.version-required", "Güncellemede sürüm (version) zorunlu");
        }
        return CustomerDto.of(customers.update(scope(), id, r.version(), r.fullName(), r.phone(), r.email()));
    }

    private ServiceScope scope() {
        return Scopes.of(currentUser.current());
    }
}
