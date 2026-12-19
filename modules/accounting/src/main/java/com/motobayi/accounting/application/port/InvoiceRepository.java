package com.motobayi.accounting.application.port;

import com.motobayi.accounting.domain.Invoice;
import com.motobayi.accounting.domain.InvoiceStatus;
import com.motobayi.accounting.domain.InvoiceType;
import com.motobayi.accounting.domain.PaymentStatus;
import com.motobayi.accounting.domain.SourceType;
import com.motobayi.shared.domain.Money;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResult;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InvoiceRepository {

    Optional<Invoice> findById(UUID id);

    /** Ekler ya da günceller; sürüm kontrolü yapar. */
    Invoice save(Invoice invoice);

    void delete(Invoice invoice);

    boolean existsForSource(UUID ownerId, SourceType type, UUID sourceId);

    long nextNumber();

    PageResult<Summary> search(Query query, PageQuery page);

    /** Carinin bu türdeki, açık tutarı olan kesilmiş faturaları (tahsilat/ödeme dağıtımı için), eskiden yeniye. */
    List<Summary> open(UUID accountId, InvoiceType type);

    /** Bu faturadan kesilen iadeler. */
    List<Summary> returnsOf(UUID invoiceId);

    /**
     * @param ownerIdOrNull null: tüm organizasyonlar (platform)
     * @param overdueOn     verilirse yalnızca bu güne göre vadesi geçmiş açık faturalar
     */
    record Query(UUID ownerIdOrNull, Collection<InvoiceType> types, Collection<InvoiceStatus> statuses, PaymentStatus paymentStatus,
                 UUID accountIdOrNull, UUID sourceIdOrNull, String text, LocalDate overdueOn) {
    }

    record Summary(UUID id, UUID ownerId, InvoiceType type, InvoiceStatus status, String number, UUID accountId,
                   String counterpartyName, SourceType sourceType, UUID sourceId, String sourceNumber, boolean mirror,
                   LocalDate issueDate, LocalDate dueDate, Money net, Money vat, Money gross, Money open,
                   PaymentStatus paymentStatus, java.time.Instant createdAt) {
    }
}
