package com.motobayi.inventory.domain;

import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.ForbiddenException;
import com.motobayi.shared.domain.Money;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TransferTest {

    static final UUID DISTRIBUTOR = UUID.randomUUID();
    static final UUID DEALER = UUID.randomUUID();
    static final Instant NOW = Instant.parse("2026-12-19T10:00:00Z");

    final Warehouse central = Warehouse.create(DISTRIBUTOR, "MERKEZ", "Merkez", true);
    final Warehouse dealerMain = Warehouse.create(DEALER, "ANA", "Ana depo", false);
    final Warehouse dealerBranch = Warehouse.create(DEALER, "SUBE", "Şube", false);
    final UUID part = UUID.randomUUID();

    @Test
    void sameOrganizationTransferCompletesImmediately() {
        Transfer t = Transfer.create("TR-1", dealerMain, dealerBranch, List.of(new TransferLine(1, part, 2, null, null)), null, UUID.randomUUID(), NOW);

        assertThat(t.status()).isEqualTo(TransferStatus.COMPLETED);
        assertThat(t.interOrganization()).isFalse();
    }

    @Test
    void interOrganizationTransferWaitsForReceiverAndNeedsPrice() {
        assertThatThrownBy(() -> Transfer.create("TR-2", central, dealerMain, List.of(new TransferLine(1, part, 2, null, null)), null, UUID.randomUUID(), NOW))
                .isInstanceOf(DomainException.class).extracting("code").isEqualTo("transfer.price-required");

        Transfer t = Transfer.create("TR-2", central, dealerMain, List.of(new TransferLine(1, part, 2, Money.tl("100"), null)), null, UUID.randomUUID(), NOW);
        assertThat(t.status()).isEqualTo(TransferStatus.IN_TRANSIT);

        assertThatThrownBy(() -> t.receive(DISTRIBUTOR, UUID.randomUUID(), NOW)).isInstanceOf(ForbiddenException.class);
        t.receive(DEALER, UUID.randomUUID(), NOW);
        assertThat(t.status()).isEqualTo(TransferStatus.RECEIVED);
        assertThatThrownBy(() -> t.cancel(DISTRIBUTOR, UUID.randomUUID(), NOW)).extracting("code").isEqualTo("transfer.not-in-transit");
    }

    @Test
    void rejectsSameWarehouseAndDuplicateParts() {
        assertThatThrownBy(() -> Transfer.create("TR-3", dealerMain, dealerMain, List.of(new TransferLine(1, part, 1, null, null)), null, null, NOW))
                .extracting("code").isEqualTo("transfer.same-warehouse");
        assertThatThrownBy(() -> Transfer.create("TR-3", dealerMain, dealerBranch,
                List.of(new TransferLine(1, part, 1, null, null), new TransferLine(2, part, 1, null, null)), null, null, NOW))
                .extracting("code").isEqualTo("transfer.duplicate-part");
    }
}
