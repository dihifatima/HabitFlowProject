package org.emsi.HabitFlowProject.controller.dto;

import jakarta.validation.constraints.NotNull;
import org.emsi.HabitFlowProject.enumeration.NotificationFrequency;

public record NotificationPreferencesRequest(
        @NotNull(message = "notificationsEnabled est obligatoire") Boolean notificationsEnabled,
        @NotNull(message = "notificationFrequency est obligatoire") NotificationFrequency notificationFrequency
) {}
