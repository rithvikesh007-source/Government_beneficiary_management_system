package com.gsbms.controller;

import com.gsbms.domain.enums.RoleCode;
import com.gsbms.domain.enums.UserStatus;
import com.gsbms.dto.common.PageResponse;
import com.gsbms.dto.user.CreateUserRequest;
import com.gsbms.dto.user.TemporaryPasswordResponse;
import com.gsbms.dto.user.UpdateRolesRequest;
import com.gsbms.dto.user.UpdateUserRequest;
import com.gsbms.dto.user.UpdateUserStatusRequest;
import com.gsbms.dto.user.UserCreationResponse;
import com.gsbms.dto.user.UserDetailResponse;
import com.gsbms.dto.user.UserSummaryResponse;
import com.gsbms.service.UserManagementService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Administrator-only staff account administration. */
@RestController
@RequestMapping("/api/users")
@PreAuthorize("hasRole('ADMINISTRATOR')")
public class UserController {

    private final UserManagementService userManagementService;

    public UserController(UserManagementService userManagementService) {
        this.userManagementService = userManagementService;
    }

    @GetMapping
    public PageResponse<UserSummaryResponse> list(
            @RequestParam(defaultValue = "") String search,
            @RequestParam(required = false) RoleCode role,
            @RequestParam(required = false) UserStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return userManagementService.list(search, role, status, page, size);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserCreationResponse create(@Valid @RequestBody CreateUserRequest request) {
        return userManagementService.create(request);
    }

    @GetMapping("/{id}")
    public UserDetailResponse get(@PathVariable Long id) {
        return userManagementService.get(id);
    }

    @PutMapping("/{id}")
    public UserDetailResponse update(@PathVariable Long id,
                                     @Valid @RequestBody UpdateUserRequest request) {
        return userManagementService.update(id, request);
    }

    @PatchMapping("/{id}/status")
    public UserDetailResponse changeStatus(@PathVariable Long id,
                                           @Valid @RequestBody UpdateUserStatusRequest request) {
        return userManagementService.changeStatus(id, request.status());
    }

    @PutMapping("/{id}/roles")
    public UserDetailResponse replaceRoles(@PathVariable Long id,
                                           @Valid @RequestBody UpdateRolesRequest request) {
        return userManagementService.replaceRoles(id, request);
    }

    @PostMapping("/{id}/reset-password")
    public TemporaryPasswordResponse resetPassword(@PathVariable Long id) {
        return userManagementService.resetPassword(id);
    }
}