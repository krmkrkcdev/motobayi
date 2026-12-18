package com.motobayi.identity.domain;

import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.OrganizationType;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static com.motobayi.identity.domain.Fixtures.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RoleTest {

    @Test
    void replacesPermissions() {
        Role role = Role.create("SERVICE_ADVISOR_2", "Danışman", OrganizationType.DEALER);

        role.replacePermissions(Map.of(PARTS, PermissionLevel.VIEW, WARRANTY, PermissionLevel.EDIT));

        assertThat(role.permissions())
                .containsEntry("CATALOG_PARTS", PermissionLevel.VIEW)
                .containsEntry("WARRANTY_CLAIMS", PermissionLevel.EDIT);
    }

    @Test
    void rejectsLevelAbovePageMaximum() {
        Role role = Role.create("ANALYST", "Analist", OrganizationType.DEALER);

        assertThatThrownBy(() -> role.replacePermissions(Map.of(REPORTS, PermissionLevel.EDIT)))
                .isInstanceOf(DomainException.class)
                .extracting("code").isEqualTo("role.level-not-allowed");
    }

    @Test
    void platformOnlyPagesCannotBeGrantedToDealerRoles() {
        Role role = Role.create("DEALER_X", "Bayi X", OrganizationType.DEALER);

        assertThatThrownBy(() -> role.replacePermissions(Map.of(ADMIN_ROLES, PermissionLevel.VIEW)))
                .extracting("code").isEqualTo("role.platform-only-page");
    }

    @Test
    void failedReplaceLeavesExistingPermissionsUntouched() {
        Role role = Role.create("DEALER_Y", "Bayi Y", OrganizationType.DEALER);
        role.replacePermissions(Map.of(PARTS, PermissionLevel.VIEW));

        assertThatThrownBy(() -> role.replacePermissions(Map.of(PARTS, PermissionLevel.EDIT, REPORTS, PermissionLevel.APPROVE)))
                .isInstanceOf(DomainException.class);

        assertThat(role.permissions()).containsExactlyEntriesOf(Map.of("CATALOG_PARTS", PermissionLevel.VIEW));
    }

    @Test
    void validatesCode() {
        assertThatThrownBy(() -> Role.create("bad code", "x", OrganizationType.DEALER))
                .extracting("code").isEqualTo("role.invalid-code");
    }

    @Test
    void systemRolesAndRolesInUseCannotBeDeleted() {
        Role system = new Role(java.util.UUID.randomUUID(), "TECHNICIAN", "Teknisyen", OrganizationType.DEALER, true, Map.of(), 0);
        Role custom = Role.create("CUSTOM", "Özel", OrganizationType.DEALER);

        assertThatThrownBy(() -> system.ensureDeletable(0)).extracting("code").isEqualTo("role.system-not-deletable");
        assertThatThrownBy(() -> custom.ensureDeletable(3)).extracting("code").isEqualTo("role.in-use");
        custom.ensureDeletable(0);
    }
}
