package com.motobayi.warranty.adapter.out.persistence;

import com.motobayi.warranty.domain.ClaimEvent;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "warranty_claim_event")
class ClaimEventEntity {

    @Id
    private UUID id;
    private Instant at;
    private UUID actorId;
    private String actorName;
    @Enumerated(EnumType.STRING)
    private ClaimEvent.Action action;
    private String note;

    protected ClaimEventEntity() {
    }

    static ClaimEventEntity newFrom(ClaimEvent e) {
        ClaimEventEntity x = new ClaimEventEntity();
        x.id = e.id();
        x.at = e.at();
        x.actorId = e.actorId();
        x.actorName = e.actorName();
        x.action = e.action();
        x.note = e.note();
        return x;
    }

    UUID id() {
        return id;
    }

    ClaimEvent toDomain() {
        return new ClaimEvent(id, at, actorId, actorName, action, note);
    }
}
