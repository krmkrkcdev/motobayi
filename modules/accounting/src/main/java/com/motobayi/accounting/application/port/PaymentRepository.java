package com.motobayi.accounting.application.port;

import com.motobayi.accounting.domain.Payment;
import com.motobayi.accounting.domain.PaymentDirection;
import com.motobayi.accounting.domain.PaymentMethod;
import com.motobayi.shared.domain.Money;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResult;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository {

    Payment insert(Payment payment);

    Optional<Payment> findById(UUID id);

    long nextNumber();

    PageResult<Summary> search(UUID ownerIdOrNull, PaymentDirection directionOrNull, UUID accountIdOrNull, String text, PageQuery page);

    /** Bu faturaya dağıtılmış tahsilat/ödemeler. */
    List<InvoicePayment> forInvoice(UUID invoiceId);

    record Summary(UUID id, UUID ownerId, PaymentDirection direction, String number, UUID accountId, String accountName,
                   LocalDate date, Money amount, Money allocated, PaymentMethod method, String note) {
    }

    record InvoicePayment(UUID paymentId, String number, PaymentDirection direction, LocalDate date, PaymentMethod method,
                          Money amount) {
    }
}
