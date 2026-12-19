package com.motobayi.accounting.application.port;

import com.motobayi.accounting.api.AccountingEvents;

/**
 * Dış muhasebe programına aktarım (ADR-0006). Gerçek bir program (Logo, Mikro, Zirve...) için yeni bir adapter yazmak
 * yeter; uygulamanın geri kalanı değişmez. Adapter zaman aşımı, yeniden deneme ve devre kesiciyi kendisi uygular;
 * buraya yalnızca son sonuç gelir.
 */
public interface AccountingExportPort {

    /**
     * Faturayı aktarır ve dış sistemdeki kayıt numarasını döner. Aynı fatura ikinci kez gönderilirse dış sistem aynı
     * numarayı döner (fatura kimliği idempotency anahtarıdır).
     *
     * @throws ExportFailedException tüm denemeler başarısızsa ya da devre açıksa
     */
    String export(AccountingEvents.InvoiceIssued invoice);

    /** Aktarımın neden olmadığını kullanıcıya anlatan hata. {@code circuitOpen}: dış sistem çağrılmadı bile. */
    final class ExportFailedException extends RuntimeException {
        private final boolean circuitOpen;

        public ExportFailedException(String message, boolean circuitOpen, Throwable cause) {
            super(message, cause);
            this.circuitOpen = circuitOpen;
        }

        public boolean circuitOpen() {
            return circuitOpen;
        }
    }
}
