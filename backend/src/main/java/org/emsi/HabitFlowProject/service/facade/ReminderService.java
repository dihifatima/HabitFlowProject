package org.emsi.HabitFlowProject.service.facade;

import org.emsi.HabitFlowProject.controller.dto.ReminderRequest;
import org.emsi.HabitFlowProject.controller.dto.ReminderResponse;

import java.util.List;
import java.util.UUID;

public interface ReminderService {
    List<ReminderResponse> getAll(Long ownerId, UUID habitId);
    ReminderResponse getById(Long ownerId, UUID habitId, UUID reminderId);
    ReminderResponse create(Long ownerId, UUID habitId, ReminderRequest request);
    ReminderResponse update(Long ownerId, UUID habitId, UUID reminderId, ReminderRequest request);
    ReminderResponse setEnabled(Long ownerId, UUID habitId, UUID reminderId, boolean enabled);
    void delete(Long ownerId, UUID habitId, UUID reminderId);
}
