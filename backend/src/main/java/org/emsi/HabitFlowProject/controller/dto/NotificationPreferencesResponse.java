package org.emsi.HabitFlowProject.controller.dto;

import org.emsi.HabitFlowProject.enumeration.NotificationFrequency;

public record NotificationPreferencesResponse(
        boolean notificationsEnabled,
        NotificationFrequency notificationFrequency
) {}
