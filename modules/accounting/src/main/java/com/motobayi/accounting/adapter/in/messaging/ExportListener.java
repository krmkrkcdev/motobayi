package com.motobayi.accounting.adapter.in.messaging;

import com.motobayi.accounting.api.AccountingEvents;
import com.motobayi.accounting.application.ExportService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * "Fatura kesildi" olayından dış muhasebe aktarımı. {@code processed_event} kullanılmaz: idempotency anahtarı fatura
 * kimliğidir ve durum tablosu zaten fatura başına tek satırdır ("aktarıldı" ise ikinci olay hiçbir şey yapmaz).
 * Transaction yok: dış sistemi beklerken veritabanı bağlantısı tutulmaz (bkz. {@link ExportService}).
 */
@Component
class ExportListener {

    static final String CONSUMER = "accounting.export";

    private final ExportService exports;
    private final JsonMapper json;

    ExportListener(ExportService exports, JsonMapper json) {
        this.exports = exports;
        this.json = json;
    }

    @KafkaListener(id = CONSUMER, topics = AccountingEvents.INVOICE_ISSUED_TOPIC, groupId = CONSUMER)
    public void onInvoiceIssued(String payload) {
        exports.onIssued(json.readValue(payload, AccountingEvents.InvoiceIssued.class));
    }
}
