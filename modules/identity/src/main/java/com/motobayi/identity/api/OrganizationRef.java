package com.motobayi.identity.api;

import com.motobayi.shared.domain.OrganizationType;

import java.util.UUID;

/**
 * Diğer modüllere açılan, organizasyonun yalnızca kimlik bilgisi (iç modeli değil).
 *
 * @param taxNumber vergi numarası (10 hane) ya da TC kimlik no (11 hane); faturada karşı tarafın bilgisi olarak kopyalanır
 */
public record OrganizationRef(UUID id, String code, String name, OrganizationType type, String taxNumber) {
}
