package com.motobayi.inventory.domain;

import com.motobayi.shared.domain.DomainException;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StockBalanceTest {

    StockBalance balance = new StockBalance(UUID.randomUUID(), UUID.randomUUID(), 10, 0);

    @Test
    void reservationReducesAvailableButNotOnHand() {
        balance.reserve(4);

        assertThat(balance.onHand()).isEqualTo(10);
        assertThat(balance.available()).isEqualTo(6);
    }

    @Test
    void cannotReserveOrIssueMoreThanAvailable() {
        balance.reserve(8);

        assertThatThrownBy(() -> balance.reserve(3)).isInstanceOf(DomainException.class)
                .extracting("code").isEqualTo("inventory.insufficient-stock");
        assertThatThrownBy(() -> balance.issue(3)).extracting("code").isEqualTo("inventory.insufficient-stock");
    }

    @Test
    void issuingReservedReducesBoth() {
        balance.reserve(4);
        balance.issueReserved(4);

        assertThat(balance.onHand()).isEqualTo(6);
        assertThat(balance.reserved()).isZero();
    }

    @Test
    void releaseMakesQuantityAvailableAgain() {
        balance.reserve(4);
        balance.releaseReservation(4);

        assertThat(balance.available()).isEqualTo(10);
    }

    @Test
    void rejectsNonPositiveQuantities() {
        assertThatThrownBy(() -> balance.receive(0)).extracting("code").isEqualTo("inventory.invalid-quantity");
    }
}
