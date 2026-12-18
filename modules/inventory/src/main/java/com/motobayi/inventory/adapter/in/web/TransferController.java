package com.motobayi.inventory.adapter.in.web;

import com.motobayi.identity.api.CurrentUser;
import com.motobayi.identity.api.CurrentUserProvider;
import com.motobayi.inventory.adapter.in.web.Dtos.TransferDto;
import com.motobayi.inventory.adapter.in.web.Dtos.TransferRequest;
import com.motobayi.inventory.application.InventoryViews.TransferView;
import com.motobayi.inventory.application.TransferService;
import com.motobayi.inventory.application.TransferService.LineRequest;
import com.motobayi.shared.domain.Money;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/inventory/transfers")
class TransferController {

    private final TransferService transfers;
    private final CurrentUserProvider currentUser;

    TransferController(TransferService transfers, CurrentUserProvider currentUser) {
        this.transfers = transfers;
        this.currentUser = currentUser;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('INVENTORY_TRANSFERS:VIEW')")
    PageResponse<TransferDto> list(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        CurrentUser u = user();
        return PageResponse.of(transfers.list(Scopes.of(u), new PageQuery(page, size)), v -> dto(v, u));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('INVENTORY_TRANSFERS:VIEW')")
    TransferDto get(@PathVariable UUID id) {
        CurrentUser u = user();
        return dto(transfers.get(Scopes.of(u), id), u);
    }

    /**
     * EDIT yetkisi şirket içi transfer için yeter; başka organizasyona sevkiyat satış olduğu için servis ayrıca
     * APPROVE yetkisini kontrol eder (hangisinin gerektiği isteğin içeriğine göre belli olur, URL'ye göre değil).
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('INVENTORY_TRANSFERS:EDIT')")
    TransferDto create(@Valid @RequestBody TransferRequest r) {
        CurrentUser u = user();
        var lines = r.lines().stream()
                .map(l -> new LineRequest(l.partId(), l.quantity(), l.unitPrice() == null ? null : Money.of(l.unitPrice(), Money.TRY)))
                .toList();
        return dto(transfers.create(Scopes.of(u), u.has("INVENTORY_TRANSFERS:APPROVE"), r.fromWarehouseId(), r.toWarehouseId(),
                lines, r.note(), u.userId()), u);
    }

    @PostMapping("/{id}/receive")
    @PreAuthorize("hasAuthority('INVENTORY_TRANSFERS:EDIT')")
    TransferDto receive(@PathVariable UUID id) {
        CurrentUser u = user();
        return dto(transfers.receive(Scopes.of(u), id, u.userId()), u);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('INVENTORY_TRANSFERS:APPROVE')")
    TransferDto cancel(@PathVariable UUID id) {
        CurrentUser u = user();
        return dto(transfers.cancel(Scopes.of(u), id, u.userId()), u);
    }

    private static TransferDto dto(TransferView v, CurrentUser u) {
        return TransferDto.of(v, u.organizationId(), u.isPlatform());
    }

    private CurrentUser user() {
        return currentUser.current();
    }
}
