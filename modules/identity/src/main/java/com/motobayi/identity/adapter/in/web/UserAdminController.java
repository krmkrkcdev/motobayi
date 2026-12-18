package com.motobayi.identity.adapter.in.web;

import com.motobayi.identity.adapter.in.web.Dtos.AssignRolesRequest;
import com.motobayi.identity.adapter.in.web.Dtos.CreateUserRequest;
import com.motobayi.identity.adapter.in.web.Dtos.RoleRef;
import com.motobayi.identity.adapter.in.web.Dtos.SetActiveRequest;
import com.motobayi.identity.adapter.in.web.Dtos.UserDto;
import com.motobayi.identity.api.CurrentUserProvider;
import com.motobayi.identity.application.UserAdminService;
import com.motobayi.identity.application.UserAdminService.CreateUserCommand;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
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
@RequestMapping("/api/v1/admin/users")
class UserAdminController {

    private final UserAdminService users;
    private final CurrentUserProvider currentUser;

    UserAdminController(UserAdminService users, CurrentUserProvider currentUser) {
        this.users = users;
        this.currentUser = currentUser;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('ADMIN_USERS:VIEW')")
    PageResponse<UserDto> search(@RequestParam(required = false) UUID organizationId,
                                 @RequestParam(required = false) String q,
                                 @RequestParam(defaultValue = "0") int page,
                                 @RequestParam(defaultValue = "20") int size) {
        var result = users.search(actor(), organizationId, q, new PageQuery(page, size));
        return PageResponse.of(result, UserDto::of);
    }

    @GetMapping("/assignable-roles")
    @PreAuthorize("hasAuthority('ADMIN_USERS:VIEW')")
    List<RoleRef> assignableRoles(@RequestParam UUID organizationId) {
        return users.assignableRoles(actor(), organizationId).stream().map(RoleRef::of).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('ADMIN_USERS:EDIT')")
    UserDto create(@Valid @RequestBody CreateUserRequest r) {
        return UserDto.of(users.create(actor(), new CreateUserCommand(
                r.username(), r.fullName(), r.email(), r.organizationId(), r.roleIds(), r.temporaryPassword())));
    }

    @PutMapping("/{id}/roles")
    @PreAuthorize("hasAuthority('ADMIN_USERS:EDIT')")
    UserDto assignRoles(@PathVariable UUID id, @Valid @RequestBody AssignRolesRequest request) {
        return UserDto.of(users.assignRoles(actor(), id, request.roleIds()));
    }

    @PutMapping("/{id}/active")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('ADMIN_USERS:EDIT')")
    void setActive(@PathVariable UUID id, @Valid @RequestBody SetActiveRequest request) {
        users.setActive(actor(), id, request.active());
    }

    private com.motobayi.identity.domain.Actor actor() {
        return Actors.of(currentUser.current());
    }
}
