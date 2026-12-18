package org.emsi.HabitFlowProject.controller.facade;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.emsi.HabitFlowProject.controller.dto.ReminderEnabledRequest;
import org.emsi.HabitFlowProject.controller.dto.ReminderRequest;
import org.emsi.HabitFlowProject.controller.dto.ReminderResponse;
import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.service.facade.ReminderService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/client/habits/{habitId}/reminders")
@PreAuthorize("hasAuthority('CLIENT')")
@RequiredArgsConstructor
@Tag(name = "Rappels")
@SecurityRequirement(name = "BearerAuth")
public class ReminderController {

    private final ReminderService reminders;

    @GetMapping
    public List<ReminderResponse> getAll(@Parameter(hidden = true) @AuthenticationPrincipal Client client,
                                         @PathVariable UUID habitId) {
        return reminders.getAll(client.getId(), habitId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ReminderResponse create(@Parameter(hidden = true) @AuthenticationPrincipal Client client,
                                   @PathVariable UUID habitId,
                                   @Valid @RequestBody ReminderRequest request) {
        return reminders.create(client.getId(), habitId, request);
    }

    @GetMapping("/{reminderId}")
    public ReminderResponse getById(@Parameter(hidden = true) @AuthenticationPrincipal Client client,
                                    @PathVariable UUID habitId, @PathVariable UUID reminderId) {
        return reminders.getById(client.getId(), habitId, reminderId);
    }

    @PutMapping("/{reminderId}")
    public ReminderResponse update(@Parameter(hidden = true) @AuthenticationPrincipal Client client,
                                   @PathVariable UUID habitId, @PathVariable UUID reminderId,
                                   @Valid @RequestBody ReminderRequest request) {
        return reminders.update(client.getId(), habitId, reminderId, request);
    }

    @PatchMapping("/{reminderId}/enabled")
    public ReminderResponse setEnabled(@Parameter(hidden = true) @AuthenticationPrincipal Client client,
                                       @PathVariable UUID habitId, @PathVariable UUID reminderId,
                                       @Valid @RequestBody ReminderEnabledRequest request) {
        return reminders.setEnabled(client.getId(), habitId, reminderId, request.enabled());
    }

    @DeleteMapping("/{reminderId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@Parameter(hidden = true) @AuthenticationPrincipal Client client,
                       @PathVariable UUID habitId, @PathVariable UUID reminderId) {
        reminders.delete(client.getId(), habitId, reminderId);
    }
}