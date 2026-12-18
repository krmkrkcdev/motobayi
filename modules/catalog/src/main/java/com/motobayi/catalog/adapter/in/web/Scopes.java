package com.motobayi.catalog.adapter.in.web;

import com.motobayi.catalog.domain.CatalogScope;
import com.motobayi.identity.api.CurrentUser;

/** identity'nin kullanıcı modelini katalogun kendi kiracı kuralı nesnesine çevirir (domain identity'yi tanımaz). */
final class Scopes {

    static CatalogScope of(CurrentUser user) {
        return new CatalogScope(user.organizationType(), user.organizationId(), user.linkedOrganizationIds());
    }

    private Scopes() {
    }
}
