package com.motobayi.inventory.adapter.in.web;

import com.motobayi.identity.api.CurrentUser;
import com.motobayi.identity.api.CurrentUserProvider;
import com.motobayi.inventory.adapter.in.web.Dtos.CreateWarehouseRequest;
import com.motobayi.inventory.adapter.in.web.Dtos.CriticalRowDto;
import com.motobayi.inventory.adapter.in.web.Dtos.MinimumStockRequest;
import com.motobayi.inventory.adapter.in.web.Dtos.MovementDto;
import com.motobayi.inventory.adapter.in.web.Dtos.ReceiptRequest;
import com.motobayi.inventory.adapter.in.web.Dtos.StockRowDto;
import com.motobayi.inventory.adapter.in.web.Dtos.WarehouseDto;
import com.motobayi.inventory.application.InventoryViews.WarehouseView;
import com.motobayi.inventory.application.StockService;
import com.motobayi.inventory.application.StockService.ReceiptLine;
import com.motobayi.inventory.application.WarehouseService;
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

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/inventory")
class StockController {

    private static final String VIEW = "hasAnyAuthority('INVENTORY_STOCK:VIEW', 'INVENTORY_TRANSFERS:VIEW')";

    private final WarehouseService warehouses;
    private final StockService stock;
    private final CurrentUserProvider currentUser;

    StockController(WarehouseService warehouses, StockService stock, CurrentUserProvider currentUser) {
        this.warehouses = warehouses;
        this.stock = stock;
        this.currentUser = currentUser;
    }

    /** {@code transferTargets=true}: transfer ekranında alıcı olarak seçilebilecek depolar da gelir. */
    @GetMapping("/warehouses")
    @PreAuthorize(VIEW)
    List<WarehouseDto> warehouses(@RequestParam(required = false) UUID organizationId,
                                  @RequestParam(defaultValue = "false") boolean transferTargets) {
        return warehouses.list(Scopes.of(user()), organizationId, transferTargets).stream().map(WarehouseDto::of).toList();
    }

    @PostMapping("/warehouses")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('INVENTORY_STOCK:EDIT')")
    WarehouseDto createWarehouse(@Valid @RequestBody CreateWarehouseRequest r) {
        CurrentUser u = user();
        return WarehouseDto.of(new WarehouseView(warehouses.create(Scopes.of(u), r.code(), r.name()), u.organizationName()));
    }

    @GetMapping("/warehouses/{id}/stock")
    @PreAuthorize("hasAuthority('INVENTORY_STOCK:VIEW')")
    PageResponse<StockRowDto> stock(@PathVariable UUID id, @RequestParam(required = false) String q,
                                    @RequestParam(defaultValue = "false") boolean onlyInStock,
                                    @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(stock.stock(Scopes.of(user()), id, q, onlyInStock, new PageQuery(page, size)), StockRowDto::of);
    }

    @GetMapping("/warehouses/{id}/movements")
    @PreAuthorize("hasAuthority('INVENTORY_STOCK:VIEW')")
    PageResponse<MovementDto> movements(@PathVariable UUID id, @RequestParam(required = false) UUID partId,
                                        @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(stock.movements(Scopes.of(user()), id, partId, new PageQuery(page, size)), MovementDto::of);
    }

    /** Kritik stok: bayi kendi listesini, distribütör {@code dealerId} vererek bağlı bayisinin listesini görür. */
    @GetMapping("/critical-stock")
    @PreAuthorize("hasAuthority('INVENTORY_STOCK:VIEW')")
    List<CriticalRowDto> critical(@RequestParam(required = false) UUID dealerId) {
        return stock.critical(Scopes.of(user()), dealerId).stream().map(CriticalRowDto::of).toList();
    }

    @PostMapping("/receipts")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('INVENTORY_STOCK:EDIT')")
    void receive(@Valid @RequestBody ReceiptRequest r) {
        CurrentUser u = user();
        stock.receive(Scopes.of(u), r.warehouseId(),
                r.lines().stream().map(l -> new ReceiptLine(l.partId(), l.quantity(), Money.of(l.unitCost(), Money.TRY))).toList(),
                r.documentNo(), u.userId());
    }

    @PutMapping("/minimum-stock")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('INVENTORY_STOCK:EDIT')")
    void setMinimum(@Valid @RequestBody MinimumStockRequest r) {
        stock.setMinimum(Scopes.of(user()), r.dealerId(), r.partId(), r.quantity());
    }

    private CurrentUser user() {
        return currentUser.current();
    }
}
