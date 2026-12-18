package org.emsi.HabitFlowProject.service.impl;

import lombok.RequiredArgsConstructor;
import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.entity.Notification;
import org.emsi.HabitFlowProject.enumeration.NotificationFrequency;
import org.emsi.HabitFlowProject.enumeration.PushStatus;
import org.emsi.HabitFlowProject.repo.NotificationRepo;
import org.emsi.HabitFlowProject.service.facade.PushNotificationService;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * Point UNIQUE où les préférences de notification sont appliquées à l'envoi (US 6.6).
 * La notification est toujours conservée dans la boîte de réception ; seule la push est décidée ici.
 *
 * @param respectFrequency true pour un rappel d'habitude (envoyé en push seulement si REALTIME),
 *                         false pour un résumé ou un test (seul "notifications activées" compte).
 */
@Service
@RequiredArgsConstructor
public class NotificationDispatchService {

    private final NotificationRepo notificationRepo;
    private final PushNotificationService pushNotificationService;

    public void deliver(Notification notification, Client client,
                        Map<String, String> data, boolean respectFrequency) {
        if (!pushAllowed(client, respectFrequency)) {
            notification.setPushStatus(PushStatus.SKIPPED_BY_PREFERENCE);
            notificationRepo.save(notification);
            return;
        }
        pushNotificationService.sendToClientDevices(notification, data);
    }

    private boolean pushAllowed(Client client, boolean respectFrequency) {
        if (!client.isNotificationsEnabled()) {
            return false;
        }
        if (!respectFrequency) {
            return true;
        }
        // Les anciennes lignes sans fréquence sont traitées comme REALTIME
        NotificationFrequency frequency = client.getNotificationFrequency();
        return frequency == null || frequency == NotificationFrequency.REALTIME;
    }
}
