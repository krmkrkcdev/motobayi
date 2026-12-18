package com.motobayi.inventory.adapter.in.web;

import com.motobayi.identity.api.CurrentUser;
import com.motobayi.inventory.domain.InventoryScope;

final class Scopes {

    static InventoryScope of(CurrentUser user) {
        return new InventoryScope(user.organizationType(), user.organizationId(), user.linkedOrganizationIds());
    }

    private Scopes() {
    }
}
