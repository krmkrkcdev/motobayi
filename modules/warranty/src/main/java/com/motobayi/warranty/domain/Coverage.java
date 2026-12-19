package com.motobayi.warranty.domain;

import java.time.LocalDate;

/**
 * Satırın garanti kuralına göre durumu; başvuru oluşturulurken katalogdaki kurala göre yeniden hesaplanıp kopyalanır.
 * Distribütör karar verirken kuralın o günkü sonucunu görür.
 *
 * @param reason COVERED, TIME_EXPIRED, KM_EXCEEDED ya da NO_RULE
 */
public record Coverage(boolean covered, String reason, LocalDate expiresOn, Integer maxKm) {
}
