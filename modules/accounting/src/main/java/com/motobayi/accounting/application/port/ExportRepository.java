package com.motobayi.accounting.application.port;

import com.motobayi.accounting.domain.ExportStatus;
import com.motobayi.shared.domain.Money;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResult;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Aktarım durumu tablosu. Her yöntem kendi kısa transaction'ıdır: dış sistemi beklerken transaction açık tutulmaz. */
public interface ExportRepository {

    record Export(UUID invoiceId, UUID ownerId, String invoiceNumber, ExportStatus status, int attempts, String lastError,
                  String externalRef, String payload, Instant createdAt, Instant updatedAt, Instant exportedAt) {
    }

    record Summary(Export export, String invoiceType, String counterpartyName, Money gross) {
    }

    Optional<Export> find(UUID invoiceId);

    /** Satırı yoksa açar, varsa denemeyi bir artırıp "sürüyor" yapar. */
    Export start(UUID invoiceId, UUID ownerId, String invoiceNumber, String payload, Instant now);

    void markExported(UUID invoiceId, String externalRef, Instant now);

    void markFailed(UUID invoiceId, String error, Instant now);

    PageResult<Summary> search(UUID ownerIdOrNull, ExportStatus statusOrNull, String text, PageQuery page);

    Map<ExportStatus, Long> counts(UUID ownerIdOrNull);
}
