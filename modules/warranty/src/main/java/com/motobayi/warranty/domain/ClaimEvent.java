package com.motobayi.warranty.domain;

import java.time.Instant;
import java.util.UUID;

/** Başvurunun yazışma geçmişindeki bir adım: kim, ne zaman, ne yaptı, ne yazdı. Yalnızca eklenir, değiştirilmez. */
public record ClaimEvent(UUID id, Instant at, UUID actorId, String actorName, Action action, String note) {

    public enum Action { CREATED, SUBMITTED, INFO_REQUESTED, RESPONDED, DECIDED }
}
