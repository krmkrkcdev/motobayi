package com.motobayi.service.adapter.in.web;

import com.motobayi.identity.api.CurrentUser;
import com.motobayi.service.domain.ServiceScope;

final class Scopes {

    static ServiceScope of(CurrentUser user) {
        return new ServiceScope(user.organizationType(), user.organizationId(), user.linkedOrganizationIds());
    }

    private Scopes() {
    }
}
