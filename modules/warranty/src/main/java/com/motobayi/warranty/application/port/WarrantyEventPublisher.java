package com.motobayi.warranty.application.port;

import com.motobayi.warranty.domain.WarrantyClaim;

public interface WarrantyEventPublisher {

    /** Karar verildi: onaylanan tutar için bayi distribütöre fatura kesecek (6. aşama, muhasebe dinler). */
    void decided(WarrantyClaim claim);
}
