package com.motobayi.service.domain;

import java.util.Objects;

/**
 * İş emri açılırken distribütör politikasından kopyalanan kurallar. Politika sonradan değişse de
 * açık iş emri, açıldığı andaki kurallarla devam eder (oyunun ortasında kural değişmez).
 *
 * @param preApprovalRequired garanti satırı olan iş emri, müşteri onayından önce distribütör onayına gider
 */
public record ServiceRules(boolean preApprovalRequired, PhotoPolicy photoPolicy) {

    public static final ServiceRules DEFAULT = new ServiceRules(false, PhotoPolicy.OPTIONAL);

    public ServiceRules {
        Objects.requireNonNull(photoPolicy);
    }
}
