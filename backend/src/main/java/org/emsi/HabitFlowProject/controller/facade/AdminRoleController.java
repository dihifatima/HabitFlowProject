package org.emsi.HabitFlowProject.controller.facade;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.emsi.HabitFlowProject.auth.local.MessageResponse;
import org.emsi.HabitFlowProject.controller.dto.RoleResponse;
import org.emsi.HabitFlowProject.controller.dto.UpdateRolesRequest;
import org.emsi.HabitFlowProject.service.impl.AdminRoleService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('ADMIN')")
public class AdminRoleController {

    private final AdminRoleService roleService;

    @GetMapping("/roles")
    public ResponseEntity<List<RoleResponse>> roles() {
        return ResponseEntity.ok(roleService.getRoles());
    }

    @PutMapping("/clients/{id}/roles")
    public ResponseEntity<MessageResponse> updateRoles(@PathVariable Long id,
                                                       @RequestBody @Valid UpdateRolesRequest request) {
        return ResponseEntity.ok(roleService.updateRoles(id, request.roles()));
    }
}