package org.emsi.HabitFlowProject.service.facade;

import org.emsi.HabitFlowProject.controller.dto.NotificationPreferencesRequest;
import org.emsi.HabitFlowProject.controller.dto.NotificationPreferencesResponse;

public interface NotificationPreferenceService {
    NotificationPreferencesResponse get(Long clientId);
    NotificationPreferencesResponse update(Long clientId, NotificationPreferencesRequest request);
}
