package org.emsi.HabitFlowProject.controller.facade;


import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.emsi.HabitFlowProject.auth.local.MessageResponse;
import org.emsi.HabitFlowProject.controller.dto.AdminClientResponse;
import org.emsi.HabitFlowProject.controller.dto.BlockClientRequest;
import org.emsi.HabitFlowProject.controller.dto.PageResponse;
import org.emsi.HabitFlowProject.enumeration.ClientStatus;
import org.emsi.HabitFlowProject.service.facade.AdminClientService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/clients")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('ADMIN')")
public class AdminClientController {

    private final AdminClientService adminClientService;

    @GetMapping
    public ResponseEntity<PageResponse<AdminClientResponse>> getClients(
            @RequestParam(required = false) ClientStatus status,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(adminClientService.getClients(status, search, page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<AdminClientResponse> getClient(@PathVariable Long id) {
        return ResponseEntity.ok(adminClientService.getClient(id));
    }

    @PatchMapping("/{id}/block")
    public ResponseEntity<MessageResponse> block(
            @PathVariable Long id,
            @RequestBody(required = false) @Valid BlockClientRequest request) {
        String reason = request == null ? null : request.reason();
        return ResponseEntity.ok(adminClientService.blockClient(id, reason));
    }

    @PatchMapping("/{id}/unblock")
    public ResponseEntity<MessageResponse> unblock(@PathVariable Long id) {
        return ResponseEntity.ok(adminClientService.unblockClient(id));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<MessageResponse> archive(@PathVariable Long id) {
        return ResponseEntity.ok(adminClientService.archiveClient(id));
    }
}
