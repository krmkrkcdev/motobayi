package com.motobayi.inventory.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Stok modülünün yayınladığı olayların sözleşmesi. */
public final class TransferEvents {

    public static final String RECEIVED_TOPIC = "motobayi.inventory.transfer-received";
    public static final String RECEIVED_TYPE = "TransferReceived";

    private TransferEvents() {
    }

    /**
     * Organizasyonlar arası transfer alıcı tarafından teslim alındı: satış gerçekleşti. Muhasebe, gönderen için satış
     * faturası taslağı hazırlar (kesilince alıcıda ayna alış faturası oluşur). Aynı organizasyon içindeki transferler
     * satış olmadığı için olay üretmez.
     */
    public record Received(int schemaVersion, UUID transferId, String number, UUID senderId, UUID receiverId,
                           Instant receivedAt, List<Line> lines) {
    }

    /** @param unitPrice KDV hariç satış fiyatı */
    public record Line(UUID partId, String code, String name, int quantity, BigDecimal unitPrice, BigDecimal vatRate) {
    }
}
