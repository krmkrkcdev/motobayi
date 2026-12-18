package com.motobayi.identity.api;

import com.motobayi.shared.domain.OrganizationType;

import java.util.UUID;

/** Diğer modüllere açılan, organizasyonun yalnızca kimlik bilgisi (iç modeli değil). */
public record OrganizationRef(UUID id, String code, String name, OrganizationType type) {
}
