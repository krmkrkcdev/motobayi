package com.motobayi.identity.api;

import java.util.Collection;
import java.util.List;

/**
 * Diğer modüllerin organizasyon adlarına erişim noktası. Ör. katalog, bayiye özel işçilik ücretinde
 * bayinin adını göstermek için bunu kullanır; identity'nin tablolarına doğrudan erişmez.
 */
public interface OrganizationDirectory {

    List<OrganizationRef> findAll(Collection<java.util.UUID> ids);

    List<OrganizationRef> distributors();
}
