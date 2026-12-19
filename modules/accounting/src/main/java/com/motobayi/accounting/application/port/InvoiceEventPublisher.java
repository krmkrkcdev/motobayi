package com.motobayi.accounting.application.port;

import com.motobayi.accounting.domain.Invoice;

/** Fatura olaylarının çıkış kapısı (outbox). 6b'de dış muhasebe aktarımı bu olayı dinler. */
public interface InvoiceEventPublisher {

    void issued(Invoice invoice);
}
