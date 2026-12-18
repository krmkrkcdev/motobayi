package com.motobayi.identity.adapter.in.web;

import com.motobayi.identity.adapter.in.web.Dtos.CreateRoleRequest;
import com.motobayi.identity.adapter.in.web.Dtos.PageDto;
import com.motobayi.identity.adapter.in.web.Dtos.RoleDto;
import com.motobayi.identity.adapter.in.web.Dtos.UpdateRoleRequest;
import com.motobayi.identity.application.RoleAdminService;
import com.motobayi.shared.domain.OrganizationType;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin")
class RoleAdminController {

    private final RoleAdminService roles;

    RoleAdminController(RoleAdminService roles) {
        this.roles = roles;
    }

    @GetMapping("/pages")
    @PreAuthorize("hasAuthority('ADMIN_ROLES:VIEW')")
    List<PageDto> pages() {
        return roles.pages().stream().map(PageDto::of).toList();
    }

    @GetMapping("/roles")
    @PreAuthorize("hasAuthority('ADMIN_ROLES:VIEW')")
    List<RoleDto> list(@RequestParam(required = false) OrganizationType organizationType) {
        return roles.list(organizationType).stream().map(RoleDto::of).toList();
    }

    @PostMapping("/roles")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('ADMIN_ROLES:EDIT')")
    RoleDto create(@Valid @RequestBody CreateRoleRequest request) {
        return RoleDto.of(roles.create(request.code(), request.name(), request.organizationType()));
    }

    @PutMapping("/roles/{id}")
    @PreAuthorize("hasAuthority('ADMIN_ROLES:EDIT')")
    RoleDto update(@PathVariable UUID id, @Valid @RequestBody UpdateRoleRequest request) {
        return RoleDto.of(roles.update(id, request.version(), request.name(), request.permissions()));
    }

    @DeleteMapping("/roles/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('ADMIN_ROLES:EDIT')")
    void delete(@PathVariable UUID id) {
        roles.delete(id);
    }
}
