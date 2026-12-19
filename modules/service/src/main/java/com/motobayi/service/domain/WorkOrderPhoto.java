package com.motobayi.service.domain;

import java.time.Instant;
import java.util.UUID;

/** İş emri fotoğrafının kaydı. Dosyanın kendisi nesne deposunda ({@code objectKey}); veritabanında yalnızca bilgisi. */
public record WorkOrderPhoto(UUID id, UUID workOrderId, String objectKey, String contentType, long sizeBytes, String caption,
                             UUID uploadedBy, String uploadedByName, Instant uploadedAt) {
}
