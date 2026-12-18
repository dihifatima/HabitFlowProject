package org.emsi.HabitFlowProject.controller.facade;

import lombok.RequiredArgsConstructor;
import org.emsi.HabitFlowProject.controller.dto.AdminStatsResponse;
import org.emsi.HabitFlowProject.service.impl.AdminStatsService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/stats")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('ADMIN')")
public class AdminStatsController {

    private final AdminStatsService statsService;

    @GetMapping
    public ResponseEntity<AdminStatsResponse> stats() {
        return ResponseEntity.ok(statsService.getStats());
    }
}