package com.motobayi.service.adapter.in.web;

import com.motobayi.identity.api.CurrentUser;
import com.motobayi.identity.api.CurrentUserProvider;
import com.motobayi.service.adapter.in.web.Dtos.ActionRequest;
import com.motobayi.service.adapter.in.web.Dtos.LaborLineRequest;
import com.motobayi.service.adapter.in.web.Dtos.OpenWorkOrderRequest;
import com.motobayi.service.adapter.in.web.Dtos.PartLineRequest;
import com.motobayi.service.adapter.in.web.Dtos.PhotoDto;
import com.motobayi.service.adapter.in.web.Dtos.ReviewRequest;
import com.motobayi.service.adapter.in.web.Dtos.WorkOrderDto;
import com.motobayi.service.adapter.in.web.Dtos.WorkOrderSummaryDto;
import com.motobayi.service.application.PhotoService;
import com.motobayi.service.application.WorkOrderService;
import com.motobayi.service.application.WorkOrderService.Action;
import com.motobayi.service.domain.WorkOrderStatus;
import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/service/work-orders")
class WorkOrderController {

    private final WorkOrderService workOrders;
    private final PhotoService photos;
    private final CurrentUserProvider currentUser;

    WorkOrderController(WorkOrderService workOrders, PhotoService photos, CurrentUserProvider currentUser) {
        this.workOrders = workOrders;
        this.photos = photos;
        this.currentUser = currentUser;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('SERVICE_WORK_ORDERS:VIEW')")
    PageResponse<WorkOrderSummaryDto> list(@RequestParam(required = false) List<WorkOrderStatus> status,
                                           @RequestParam(required = false) String q,
                                           @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(workOrders.list(Scopes.of(user()), status == null ? List.of() : status, q, new PageQuery(page, size)),
                WorkOrderSummaryDto::of);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('SERVICE_WORK_ORDERS:VIEW')")
    WorkOrderDto get(@PathVariable UUID id) {
        return WorkOrderDto.of(workOrders.get(Scopes.of(user()), id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('SERVICE_WORK_ORDERS:EDIT')")
    WorkOrderDto open(@Valid @RequestBody OpenWorkOrderRequest r) {
        CurrentUser u = user();
        return WorkOrderDto.of(workOrders.open(Scopes.of(u), u.userId(), r.vehicleId(), r.customerId(), r.warehouseId(), r.km(), r.complaint()));
    }

    @PostMapping("/{id}/labor-lines")
    @PreAuthorize("hasAuthority('SERVICE_WORK_ORDERS:EDIT')")
    WorkOrderDto addLabor(@PathVariable UUID id, @Valid @RequestBody LaborLineRequest r) {
        return WorkOrderDto.of(workOrders.addLabor(Scopes.of(user()), id, r.version(), r.operationId(), r.payer()));
    }

    @PostMapping("/{id}/part-lines")
    @PreAuthorize("hasAuthority('SERVICE_WORK_ORDERS:EDIT')")
    WorkOrderDto addPart(@PathVariable UUID id, @Valid @RequestBody PartLineRequest r) {
        return WorkOrderDto.of(workOrders.addPart(Scopes.of(user()), id, r.version(), r.partId(), r.quantity(), r.payer()));
    }

    @DeleteMapping("/{id}/lines/{lineId}")
    @PreAuthorize("hasAuthority('SERVICE_WORK_ORDERS:EDIT')")
    WorkOrderDto removeLine(@PathVariable UUID id, @PathVariable UUID lineId, @RequestParam long version) {
        return WorkOrderDto.of(workOrders.removeLine(Scopes.of(user()), id, version, lineId));
    }

    /**
     * Durum geçişleri tek uçtan: {@code start-diagnosis, request-approval, customer-approval, check-parts, revise,
     * complete, deliver, cancel}. {@code text}: teşhis, onaylayan kişi ya da iptal nedeni.
     */
    @PostMapping("/{id}/actions/{action}")
    @PreAuthorize("hasAuthority('SERVICE_WORK_ORDERS:EDIT')")
    WorkOrderDto act(@PathVariable UUID id, @PathVariable String action, @Valid @RequestBody ActionRequest r) {
        Action a;
        try {
            a = Action.valueOf(action.toUpperCase(Locale.ROOT).replace('-', '_'));
        } catch (IllegalArgumentException e) {
            throw new DomainException("work-order.unknown-action", "Bilinmeyen işlem: " + action);
        }
        CurrentUser u = user();
        return WorkOrderDto.of(workOrders.act(Scopes.of(u), u.userId(), id, r.version(), a, r.text()));
    }

    /** Distribütör ön onayı: onay müşteri onayına geçirir, red (gerekçe zorunlu) teşhise döndürür. */
    @PostMapping("/{id}/distributor-review")
    @PreAuthorize("hasAuthority('SERVICE_WORK_ORDERS:APPROVE')")
    WorkOrderDto review(@PathVariable UUID id, @Valid @RequestBody ReviewRequest r) {
        CurrentUser u = user();
        return WorkOrderDto.of(workOrders.review(Scopes.of(u), u.userId(), u.fullName(), id, r.version(), r.approved(), r.note()));
    }

    @GetMapping("/{id}/photos")
    @PreAuthorize("hasAuthority('SERVICE_WORK_ORDERS:VIEW')")
    List<PhotoDto> photos(@PathVariable UUID id) {
        return photos.list(Scopes.of(user()), id).stream().map(PhotoDto::of).toList();
    }

    /** Dosya içeriği ilk baytlarından denetlenir; gönderilen Content-Type'a güvenilmez. */
    @PostMapping(value = "/{id}/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('SERVICE_WORK_ORDERS:EDIT')")
    PhotoDto addPhoto(@PathVariable UUID id, @RequestPart("file") MultipartFile file,
                      @RequestParam(required = false) String caption) throws IOException {
        if (caption != null && caption.length() > 200) {
            throw new DomainException("photo.caption-too-long", "Açıklama en fazla 200 karakter olabilir");
        }
        CurrentUser u = user();
        return PhotoDto.of(photos.add(Scopes.of(u), u.userId(), u.fullName(), id, file.getBytes(), caption));
    }

    @DeleteMapping("/{id}/photos/{photoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('SERVICE_WORK_ORDERS:EDIT')")
    void removePhoto(@PathVariable UUID id, @PathVariable UUID photoId) {
        photos.remove(Scopes.of(user()), id, photoId);
    }

    private CurrentUser user() {
        return currentUser.current();
    }
}
