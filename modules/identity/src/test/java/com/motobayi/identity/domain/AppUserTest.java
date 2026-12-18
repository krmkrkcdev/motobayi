package com.motobayi.identity.domain;

import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.OrganizationType;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.motobayi.identity.domain.Fixtures.org;
import static com.motobayi.identity.domain.Fixtures.role;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AppUserTest {

    @Test
    void registersWithRolesOfSameOrganizationType() {
        Organization dealer = org(OrganizationType.DEALER);
        Role technician = role(OrganizationType.DEALER, Map.of());

        AppUser user = AppUser.register(UUID.randomUUID(), "ali", "Ali Veli", "ali@x", dealer, List.of(technician));

        assertThat(user.roleIds()).containsExactly(technician.id());
        assertThat(user.active()).isTrue();
    }

    @Test
    void cannotReceiveRoleOfAnotherOrganizationType() {
        Organization dealer = org(OrganizationType.DEALER);
        Role platformAdmin = role(OrganizationType.PLATFORM, Map.of());

        assertThatThrownBy(() -> AppUser.register(UUID.randomUUID(), "ali", "Ali", null, dealer, List.of(platformAdmin)))
                .isInstanceOf(DomainException.class)
                .extracting("code").isEqualTo("user.role-org-type-mismatch");
    }
}
