package org.emsi.HabitFlowProject.service.facade;

import org.emsi.HabitFlowProject.controller.dto.NotificationResponse;
import org.emsi.HabitFlowProject.controller.dto.PageResponse;
import org.emsi.HabitFlowProject.controller.dto.TestPushResponse;
import org.emsi.HabitFlowProject.entity.Client;

import java.util.List;

public interface NotificationInboxService {
    List<NotificationResponse> getNotifications(Client client);
    List<NotificationResponse> getUnreadNotifications(Client client);
    void markAsRead(Long notificationId, Client client);
    void registerToken(Client client, String token);
    void unregisterToken(Client client, String token);

    // ---------- AJOUTS (US 6.3) ----------
    PageResponse<NotificationResponse> getNotificationsPage(Client client, int page, int size);
    NotificationResponse getById(Long notificationId, Client client);
    long countUnread(Client client);
    int markAllAsRead(Client client);
    void delete(Long notificationId, Client client);
    TestPushResponse sendTestNotification(Client client);
}
