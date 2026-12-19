package com.motobayi.accounting.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Muhasebe modülünün yayınladığı olayların sözleşmesi. */
public final class AccountingEvents {

    public static final String INVOICE_ISSUED_TOPIC = "motobayi.accounting.invoice-issued";
    public static final String INVOICE_ISSUED_TYPE = "InvoiceIssued";

    private AccountingEvents() {
    }

    /**
     * Fatura kesildi (ayna faturalar ve iadeler dahil). Dış muhasebe programına aktarım bu olayı dinler; aktarım
     * fatura kimliğiyle anahtarlanır, aynı fatura iki kez aktarılmaz.
     *
     * @param type SALES, PURCHASE, SALES_RETURN ya da PURCHASE_RETURN
     */
    public record InvoiceIssued(int schemaVersion, UUID invoiceId, UUID ownerId, String type, String number, LocalDate issueDate,
                                LocalDate dueDate, String counterpartyName, String counterpartyTaxNumber, String sourceType,
                                String sourceNumber, BigDecimal net, BigDecimal vat, BigDecimal gross, Instant issuedAt,
                                List<Line> lines) {
    }

    public record Line(String code, String description, BigDecimal quantity, BigDecimal unitPrice, BigDecimal vatRate,
                       BigDecimal net, BigDecimal vat) {
    }
}
