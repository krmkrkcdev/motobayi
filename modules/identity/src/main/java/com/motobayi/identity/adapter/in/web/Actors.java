package com.motobayi.identity.adapter.in.web;

import com.motobayi.identity.api.CurrentUser;
import com.motobayi.identity.domain.Actor;

final class Actors {

    static Actor of(CurrentUser user) {
        return new Actor(user.userId(), user.organizationId(), user.organizationType());
    }

    private Actors() {
    }
}
