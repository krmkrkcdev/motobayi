package com.motobayi.service.api;

import java.util.Optional;
import java.util.UUID;

/**
 * Bayi müşterisinin fatura için gereken bilgileri. Muhasebe, iş emrinden müşteri faturası hazırlarken alıcının adını
 * buradan alır ve faturaya kopyalar. Kiracı kontrolü yapmaz: çağıran, müşterinin hangi bayiye ait olduğuna bakar.
 */
public interface CustomerDirectory {

    Optional<CustomerRef> find(UUID customerId);

    record CustomerRef(UUID id, UUID dealerId, String fullName, String phone, String email) {
    }
}
