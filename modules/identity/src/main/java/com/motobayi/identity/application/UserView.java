package com.motobayi.identity.application;

import com.motobayi.identity.domain.AppUser;
import com.motobayi.identity.domain.Role;

import java.util.List;

/** Kullanıcı listesi için okuma modeli: kullanıcı + organizasyon adı + rolleri. */
public record UserView(AppUser user, String organizationName, List<Role> roles) {
}
