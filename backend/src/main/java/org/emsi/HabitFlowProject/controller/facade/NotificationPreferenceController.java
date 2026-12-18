package org.emsi.HabitFlowProject.controller.facade;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.emsi.HabitFlowProject.controller.dto.NotificationPreferencesRequest;
import org.emsi.HabitFlowProject.controller.dto.NotificationPreferencesResponse;
import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.service.facade.NotificationPreferenceService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/notifications/preferences")
@PreAuthorize("hasAuthority('CLIENT')")
@RequiredArgsConstructor
public class NotificationPreferenceController {

    private final NotificationPreferenceService preferences;

    @GetMapping
    public NotificationPreferencesResponse get(@AuthenticationPrincipal Client client) {
        return preferences.get(client.getId());
    }

    @PutMapping
    public NotificationPreferencesResponse update(@AuthenticationPrincipal Client client,
                                                  @Valid @RequestBody NotificationPreferencesRequest request) {
        return preferences.update(client.getId(), request);
    }
}
