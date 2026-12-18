package com.motobayi.identity.domain;

import com.motobayi.shared.domain.OrganizationType;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static com.motobayi.identity.domain.Fixtures.role;
import static org.assertj.core.api.Assertions.assertThat;

class EffectivePermissionsTest {

    @Test
    void highestLevelWinsAcrossRoles() {
        Role a = role(OrganizationType.DEALER, Map.of("CATALOG_PARTS", PermissionLevel.VIEW, "REPORTS", PermissionLevel.VIEW));
        Role b = role(OrganizationType.DEALER, Map.of("CATALOG_PARTS", PermissionLevel.EDIT));

        EffectivePermissions permissions = EffectivePermissions.of(List.of(a, b));

        assertThat(permissions.byPage())
                .containsEntry("CATALOG_PARTS", PermissionLevel.EDIT)
                .containsEntry("REPORTS", PermissionLevel.VIEW);
    }

    @Test
    void higherLevelsImplyLowerAuthorities() {
        Role approver = role(OrganizationType.DISTRIBUTOR, Map.of("WARRANTY_CLAIMS", PermissionLevel.APPROVE));

        assertThat(EffectivePermissions.of(List.of(approver)).toAuthorities())
                .containsExactlyInAnyOrder("WARRANTY_CLAIMS:VIEW", "WARRANTY_CLAIMS:EDIT", "WARRANTY_CLAIMS:APPROVE");
    }

    @Test
    void noRolesMeansNoAuthorities() {
        assertThat(EffectivePermissions.of(List.of()).toAuthorities()).isEmpty();
    }
}
