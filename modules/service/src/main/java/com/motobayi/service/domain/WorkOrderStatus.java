package com.motobayi.service.domain;

import java.util.Set;

/**
 * İş emri durum akışı:
 * <pre>
 * RECEIVED → DIAGNOSIS → AWAITING_CUSTOMER_APPROVAL → (WAITING_PARTS) → IN_PROGRESS → COMPLETED → DELIVERED
 *                ↑                 │                       │               │
 *                └──── revize ─────┴───────────────────────┴───────────────┘
 * CANCELLED: tamamlanmamış her durumdan
 * </pre>
 * Distribütör ön onayı (AWAITING_DISTRIBUTOR_APPROVAL) 4b'de teşhis ile müşteri onayı arasına eklenecek.
 */
public enum WorkOrderStatus {
    RECEIVED,
    DIAGNOSIS,
    /** Garanti satırı var ve politika ön onay istiyor: distribütörün kararı bekleniyor. */
    AWAITING_DISTRIBUTOR_APPROVAL,
    AWAITING_CUSTOMER_APPROVAL,
    WAITING_PARTS,
    IN_PROGRESS,
    COMPLETED,
    DELIVERED,
    CANCELLED;

    private static final Set<WorkOrderStatus> CLOSED = Set.of(COMPLETED, DELIVERED, CANCELLED);
    private static final Set<WorkOrderStatus> LINES_EDITABLE = Set.of(RECEIVED, DIAGNOSIS);

    public boolean open() {
        return !CLOSED.contains(this);
    }

    /** Satırlar yalnızca kabul ve teşhiste değişir; sonrasında değişiklik "revize" ile teşhise dönerek yapılır. */
    public boolean linesEditable() {
        return LINES_EDITABLE.contains(this);
    }
}
