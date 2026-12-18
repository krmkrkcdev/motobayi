package com.motobayi.catalog.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * Distribütörün bayilerine uyguladığı servis politikası.
 *
 * @param preApprovalRequired true ise iş emrinde teşhisten sonra işe başlamadan önce distribütör onayı gerekir
 * @param photoPolicy         iş emrinde fotoğraf zorunluluğu
 */
public record DistributorPolicy(UUID distributorId, boolean preApprovalRequired, PhotoPolicy photoPolicy, long version) {

    public DistributorPolicy {
        Objects.requireNonNull(distributorId);
        Objects.requireNonNull(photoPolicy);
    }

    /** Distribütör henüz politika tanımlamadıysa geçerli olan varsayılan: ön onay yok, fotoğraf isteğe bağlı. */
    public static DistributorPolicy defaultFor(UUID distributorId) {
        return new DistributorPolicy(distributorId, false, PhotoPolicy.OPTIONAL, 0);
    }

    public DistributorPolicy change(boolean newPreApprovalRequired, PhotoPolicy newPhotoPolicy) {
        return new DistributorPolicy(distributorId, newPreApprovalRequired, newPhotoPolicy, version);
    }
}
