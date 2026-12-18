package com.motobayi.identity.domain;

import com.motobayi.shared.domain.OrganizationType;

import java.util.Map;
import java.util.UUID;

final class Fixtures {

    static final Page PARTS = new Page("CATALOG_PARTS", "Parçalar", "/catalog/parts", "catalog", 1, PermissionLevel.EDIT, false);
    static final Page REPORTS = new Page("REPORTS", "Raporlar", "/reports", "reports", 2, PermissionLevel.VIEW, false);
    static final Page WARRANTY = new Page("WARRANTY_CLAIMS", "Garanti", "/warranty/claims", "warranty", 3, PermissionLevel.APPROVE, false);
    static final Page ADMIN_ROLES = new Page("ADMIN_ROLES", "Roller", "/admin/roles", "admin", 4, PermissionLevel.EDIT, true);

    static Role role(OrganizationType type, Map<String, PermissionLevel> permissions) {
        return new Role(UUID.randomUUID(), "R_" + type, "Rol " + type, type, false, permissions, 0);
    }

    static Organization org(OrganizationType type) {
        return new Organization(UUID.randomUUID(), type, "ORG-1", "Org", null, "İstanbul", true);
    }

    private Fixtures() {
    }
}
