package org.emsi.HabitFlowProject.service.impl;

import lombok.RequiredArgsConstructor;
import org.emsi.HabitFlowProject.controller.dto.NotificationPreferencesRequest;
import org.emsi.HabitFlowProject.controller.dto.NotificationPreferencesResponse;
import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.enumeration.NotificationFrequency;
import org.emsi.HabitFlowProject.exception.ClientNotFoundException;
import org.emsi.HabitFlowProject.repo.ClientRepo;
import org.emsi.HabitFlowProject.service.facade.NotificationPreferenceService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotificationPreferenceServiceImpl implements NotificationPreferenceService {

    private final ClientRepo clients;

    @Override
    @Transactional(readOnly = true)
    public NotificationPreferencesResponse get(Long clientId) {
        return toResponse(find(clientId));
    }

    @Override
    @Transactional
    public NotificationPreferencesResponse update(Long clientId, NotificationPreferencesRequest request) {
        Client client = find(clientId);
        client.setNotificationsEnabled(request.notificationsEnabled());
        client.setNotificationFrequency(request.notificationFrequency());
        return toResponse(clients.save(client));
    }

    private Client find(Long clientId) {
        return clients.findById(clientId).orElseThrow(() -> new ClientNotFoundException(clientId));
    }

    private NotificationPreferencesResponse toResponse(Client c) {
        NotificationFrequency frequency = c.getNotificationFrequency() == null
                ? NotificationFrequency.REALTIME : c.getNotificationFrequency();
        return new NotificationPreferencesResponse(c.isNotificationsEnabled(), frequency);
    }
}
