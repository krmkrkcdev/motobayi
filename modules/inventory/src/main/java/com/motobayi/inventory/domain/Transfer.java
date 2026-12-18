package com.motobayi.inventory.domain;

import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.ForbiddenException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Depolar arası transfer belgesi.
 *
 * <p>Aynı organizasyon içinde transfer anında tamamlanır (yalnızca stok hareketi). Organizasyonlar arasında
 * iki adımlıdır: gönderen sevk eder (çıkış, mal yolda), alıcı teslim alınca giriş yapılır. Bu bir satıştır:
 * alıcının maliyeti, gönderenin maliyeti değil satır fiyatıdır; faturalar 6. aşamada bu belgeden üretilecek.
 */
public class Transfer {

    private final UUID id;
    private final String number;
    private final Warehouse from;
    private final Warehouse to;
    private final List<TransferLine> lines;
    private TransferStatus status;
    private final String note;
    private final UUID createdBy;
    private final Instant createdAt;
    private Instant closedAt;
    private UUID closedBy;
    private final long version;

    public Transfer(UUID id, String number, Warehouse from, Warehouse to, List<TransferLine> lines, TransferStatus status,
                    String note, UUID createdBy, Instant createdAt, Instant closedAt, UUID closedBy, long version) {
        this.id = Objects.requireNonNull(id);
        this.number = number;
        this.from = from;
        this.to = to;
        this.lines = new ArrayList<>(lines);
        this.status = status;
        this.note = note;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
        this.closedAt = closedAt;
        this.closedBy = closedBy;
        this.version = version;
    }

    public static Transfer create(String number, Warehouse from, Warehouse to, List<TransferLine> lines,
                                  String note, UUID createdBy, Instant now) {
        if (from.id().equals(to.id())) {
            throw new DomainException("transfer.same-warehouse", "Gönderen ve alan depo aynı olamaz");
        }
        if (!from.active() || !to.active()) {
            throw new DomainException("transfer.inactive-warehouse", "Pasif depoya/depodan transfer yapılamaz");
        }
        if (lines.isEmpty()) {
            throw new DomainException("transfer.no-lines", "Transferde en az bir satır olmalı");
        }
        Set<UUID> parts = new HashSet<>();
        for (TransferLine line : lines) {
            if (!parts.add(line.partId())) {
                throw new DomainException("transfer.duplicate-part", "Aynı parça birden fazla satırda olamaz");
            }
            boolean priced = line.unitPrice() != null;
            boolean interOrg = !from.organizationId().equals(to.organizationId());
            if (interOrg && (!priced || line.unitPrice().isNegative())) {
                throw new DomainException("transfer.price-required", "Organizasyonlar arası transferde birim fiyat zorunlu");
            }
        }
        boolean interOrg = !from.organizationId().equals(to.organizationId());
        return new Transfer(UUID.randomUUID(), number, from, to, lines,
                interOrg ? TransferStatus.IN_TRANSIT : TransferStatus.COMPLETED,
                note, createdBy, now, interOrg ? null : now, interOrg ? null : createdBy, 0);
    }

    public boolean interOrganization() {
        return !from.organizationId().equals(to.organizationId());
    }

    /** Alıcı teslim alır; yalnızca alıcı organizasyon ve yalnızca yoldaki transfer için. */
    public void receive(UUID actorOrganizationId, UUID userId, Instant now) {
        if (!to.organizationId().equals(actorOrganizationId)) {
            throw new ForbiddenException("transfer.not-receiver", "Transferi yalnızca alıcı teslim alabilir");
        }
        requireInTransit();
        status = TransferStatus.RECEIVED;
        closedAt = now;
        closedBy = userId;
    }

    /** Gönderen, alıcı teslim almadan önce iptal edebilir; mal aynı maliyetle gönderen depoya geri girer. */
    public void cancel(UUID actorOrganizationId, UUID userId, Instant now) {
        if (!from.organizationId().equals(actorOrganizationId)) {
            throw new ForbiddenException("transfer.not-sender", "Transferi yalnızca gönderen iptal edebilir");
        }
        requireInTransit();
        status = TransferStatus.CANCELLED;
        closedAt = now;
        closedBy = userId;
    }

    public void recordConsumedLayers(List<TransferLine> withLayers) {
        lines.clear();
        lines.addAll(withLayers);
    }

    private void requireInTransit() {
        if (status != TransferStatus.IN_TRANSIT) {
            throw new DomainException("transfer.not-in-transit", "Bu transfer yolda değil (durum: " + status + ")");
        }
    }

    public UUID id() { return id; }
    public String number() { return number; }
    public Warehouse from() { return from; }
    public Warehouse to() { return to; }
    public List<TransferLine> lines() { return List.copyOf(lines); }
    public TransferStatus status() { return status; }
    public String note() { return note; }
    public UUID createdBy() { return createdBy; }
    public Instant createdAt() { return createdAt; }
    public Instant closedAt() { return closedAt; }
    public UUID closedBy() { return closedBy; }
    public long version() { return version; }
}
