package com.motobayi.service.domain;

import java.time.Instant;
import java.util.UUID;

/** Distribütörün son ön onay kararı. Red edilirse not, bayinin göreceği gerekçedir. */
public record DistributorReview(boolean approved, UUID reviewerId, String reviewerName, String note, Instant at) {
}
