package com.motobayi.catalog.domain;

import com.motobayi.shared.domain.ForbiddenException;
import com.motobayi.shared.domain.OrganizationType;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CatalogScopeTest {

    static final UUID ANADOLU = UUID.randomUUID();
    static final UUID EGE = UUID.randomUUID();
    static final UUID DEALER = UUID.randomUUID();

    @Test
    void dealerReadsOnlyLinkedDistributorsAndCannotWrite() {
        var scope = new CatalogScope(OrganizationType.DEALER, DEALER, Set.of(ANADOLU));

        assertThat(scope.canRead(ANADOLU)).isTrue();
        assertThat(scope.canRead(EGE)).isFalse();
        assertThatThrownBy(() -> scope.requireCanWrite(ANADOLU)).isInstanceOf(ForbiddenException.class);
    }

    @Test
    void distributorWritesOnlyOwnCatalog() {
        var scope = new CatalogScope(OrganizationType.DISTRIBUTOR, ANADOLU, Set.of(DEALER));

        scope.requireCanWrite(ANADOLU);
        assertThatThrownBy(() -> scope.requireCanWrite(EGE)).isInstanceOf(ForbiddenException.class);
        assertThat(scope.readableDistributors()).contains(Set.of(ANADOLU));
    }

    @Test
    void platformReadsEverythingButWritesNothing() {
        var scope = new CatalogScope(OrganizationType.PLATFORM, UUID.randomUUID(), Set.of());

        assertThat(scope.readableDistributors()).isEmpty();
        assertThat(scope.canRead(EGE)).isTrue();
        assertThatThrownBy(scope::ownDistributorId).isInstanceOf(ForbiddenException.class);
    }

    @Test
    void dealerSeesOnlyItsOwnSpecialRate() {
        var scope = new CatalogScope(OrganizationType.DEALER, DEALER, Set.of(ANADOLU));

        assertThat(scope.canSeeDealerRate(DEALER)).isTrue();
        assertThat(scope.canSeeDealerRate(UUID.randomUUID())).isFalse();
    }
}
