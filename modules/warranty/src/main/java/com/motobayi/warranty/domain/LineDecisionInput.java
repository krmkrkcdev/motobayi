package com.motobayi.warranty.domain;

import java.math.BigDecimal;

/** Distribütörün bir satır için girdiği karar; tutar yalnızca kısmi onayda. */
public record LineDecisionInput(ClaimLine.Decision decision, BigDecimal partialAmount, String note) {
}
