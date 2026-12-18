package com.motobayi.identity.adapter.in.web;

import com.motobayi.identity.adapter.in.web.Dtos.MeResponse;
import com.motobayi.identity.adapter.in.web.Dtos.PageDto;
import com.motobayi.identity.api.CurrentUserProvider;
import com.motobayi.identity.application.RoleAdminService;
import com.motobayi.identity.domain.PermissionLevel;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

/**
 * Oturumdaki kullanıcı, yetkileri ve menüsü. Frontend menüyü ve buton görünürlüğünü buradan üretir.
 * (Frontend'deki gizleme yalnızca kullanıcı deneyimi içindir; asıl kontrol her API çağrısında backend'de.)
 */
@RestController
@RequestMapping("/api/v1/me")
class MeController {

    private final CurrentUserProvider currentUser;
    private final RoleAdminService roles;

    MeController(CurrentUserProvider currentUser, RoleAdminService roles) {
        this.currentUser = currentUser;
        this.roles = roles;
    }

    @GetMapping
    MeResponse me() {
        var user = currentUser.current();
        Map<String, PermissionLevel> permissions = new HashMap<>();
        for (String authority : user.authorities()) {
            String[] parts = authority.split(":");
            permissions.merge(parts[0], PermissionLevel.valueOf(parts[1]), PermissionLevel::max);
        }
        var menu = roles.pages().stream()
                .filter(p -> permissions.containsKey(p.code()))
                .map(PageDto::of)
                .toList();
        return new MeResponse(
                new MeResponse.Me(user.userId(), user.username(), user.fullName()),
                new MeResponse.Org(user.organizationId(), user.organizationType(), user.organizationName()),
                permissions, menu);
    }
}
