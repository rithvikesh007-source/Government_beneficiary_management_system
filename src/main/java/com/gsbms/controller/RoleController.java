package com.gsbms.controller;

import com.gsbms.dto.user.RoleResponse;
import com.gsbms.service.UserManagementService;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Read-only lookup of the seven fixed roles. */
@RestController
@RequestMapping("/api/roles")
@PreAuthorize("hasRole('ADMINISTRATOR')")
public class RoleController {

    private final UserManagementService userManagementService;

    public RoleController(UserManagementService userManagementService) {
        this.userManagementService = userManagementService;
    }

    @GetMapping
    public List<RoleResponse> roles() {
        return userManagementService.roles();
    }
}