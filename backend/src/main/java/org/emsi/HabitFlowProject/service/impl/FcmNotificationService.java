package org.emsi.HabitFlowProject.service.impl;

import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.emsi.HabitFlowProject.entity.Notification;
import org.emsi.HabitFlowProject.entity.NotificationPushToken;
import org.emsi.HabitFlowProject.enumeration.PushStatus;
import org.emsi.HabitFlowProject.repo.NotificationPushTokenRepo;
import org.emsi.HabitFlowProject.repo.NotificationRepo;
import org.emsi.HabitFlowProject.service.facade.PushNotificationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class FcmNotificationService implements PushNotificationService {

    private final NotificationPushTokenRepo pushTokenRepo;
    private final NotificationRepo notificationRepo;

    @Override
    @Transactional
    public void sendToClientDevices(Notification notification, Map<String, String> data) {
        Long clientId = notification.getClient().getId();
        List<NotificationPushToken> devices = pushTokenRepo.findByClient_Id(clientId);

        if (devices.isEmpty()) {
            notification.setPushStatus(PushStatus.SKIPPED_NO_DEVICE);
            notificationRepo.save(notification);
            return;
        }

        if (FirebaseApp.getApps().isEmpty()) {
            log.warn("FirebaseApp non initialisé : envoi FCM ignoré pour la notification {}", notification.getId());
            notification.setPushStatus(PushStatus.FAILED);
            notification.setPushError("FirebaseApp non initialisé");
            notificationRepo.save(notification);
            return;
        }

        List<NotificationPushToken> validDevices = devices.stream()
                .filter(d -> d.getExpoPushToken() != null && !d.getExpoPushToken().isBlank())
                .toList();

        if (validDevices.isEmpty()) {
            notification.setPushStatus(PushStatus.SKIPPED_NO_DEVICE);
            notificationRepo.save(notification);
            return;
        }

        List<String> tokens = validDevices.stream()
                .map(NotificationPushToken::getExpoPushToken)
                .toList();

        MulticastMessage message = MulticastMessage.builder()
                .addAllTokens(tokens)
                .setNotification(com.google.firebase.messaging.Notification.builder()
                        .setTitle(notification.getTitle())
                        .setBody(notification.getBody())
                        .build())
                .putAllData(data)
                .build();

        try {
            BatchResponse response = FirebaseMessaging.getInstance().sendEachForMulticast(message);
            handleResponses(validDevices, response, notification);
        } catch (FirebaseMessagingException e) {
            log.error("Erreur FCM pour le client {} : {}", clientId, e.getMessage(), e);
            notification.setPushStatus(PushStatus.FAILED);
            notification.setPushError(truncate(e.getMessage(), 500));
        }

        notificationRepo.save(notification);
    }

    private void handleResponses(List<NotificationPushToken> devices, BatchResponse response, Notification notification) {
        List<SendResponse> responses = response.getResponses();
        int successCount = response.getSuccessCount();

        for (int i = 0; i < responses.size(); i++) {
            SendResponse sendResponse = responses.get(i);
            if (!sendResponse.isSuccessful()) {
                FirebaseMessagingException ex = sendResponse.getException();
                MessagingErrorCode code = ex != null ? ex.getMessagingErrorCode() : null;
                NotificationPushToken device = devices.get(i);

                log.warn("Échec envoi FCM sur token id={} (code={}) : {}",
                        device.getId(), code, ex != null ? ex.getMessage() : "unknown");

                if (code == MessagingErrorCode.UNREGISTERED || code == MessagingErrorCode.INVALID_ARGUMENT) {
                    pushTokenRepo.delete(device);
                }
            }
        }

        if (successCount > 0) {
            notification.setPushStatus(PushStatus.SENT);
            notification.setSentAt(LocalDateTime.now());
            notification.setPushError(response.getFailureCount() > 0
                    ? response.getFailureCount() + " appareil(s) en échec"
                    : null);
        } else {
            notification.setPushStatus(PushStatus.FAILED);
            notification.setPushError("Échec sur tous les appareils (" + response.getFailureCount() + ")");
        }
    }

    private String truncate(String value, int max) {
        if (value == null) return null;
        return value.length() <= max ? value : value.substring(0, max);
    }
}