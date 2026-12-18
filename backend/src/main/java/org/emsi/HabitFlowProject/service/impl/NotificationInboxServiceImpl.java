package org.emsi.HabitFlowProject.service.impl;

import lombok.RequiredArgsConstructor;
import org.emsi.HabitFlowProject.controller.dto.NotificationResponse;
import org.emsi.HabitFlowProject.controller.dto.PageResponse;
import org.emsi.HabitFlowProject.controller.dto.TestPushResponse;
import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.entity.Notification;
import org.emsi.HabitFlowProject.entity.NotificationPushToken;
import org.emsi.HabitFlowProject.enumeration.PushStatus;
import org.emsi.HabitFlowProject.repo.NotificationPushTokenRepo;
import org.emsi.HabitFlowProject.repo.NotificationRepo;
import org.emsi.HabitFlowProject.service.facade.NotificationInboxService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class NotificationInboxServiceImpl implements NotificationInboxService {

    private final NotificationRepo notificationRepo;
    private final NotificationPushTokenRepo pushTokenRepo;
    private final NotificationDispatchService dispatchService; // AJOUT (US 6.6 : applique les préférences)

    // ---------- EXISTANT (inchangé) ----------

    @Override
    @Transactional(readOnly = true)
    public List<NotificationResponse> getNotifications(Client client) {
        return notificationRepo.findByClient_IdOrderByCreatedAtDesc(client.getId())
                .stream()
                .map(NotificationResponse::from)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<NotificationResponse> getUnreadNotifications(Client client) {
        return notificationRepo.findByClient_IdAndReadFalseOrderByCreatedAtDesc(client.getId())
                .stream()
                .map(NotificationResponse::from)
                .toList();
    }

    @Override
    @Transactional
    public void markAsRead(Long notificationId, Client client) {
        Notification notification = notificationRepo.findById(notificationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification introuvable"));

        if (!client.getId().equals(notification.getClient().getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès refusé");
        }

        notification.setRead(true);
        notificationRepo.save(notification);
    }

    @Override
    @Transactional
    public void registerToken(Client client, String token) {
        String cleanToken = token.trim();
        NotificationPushToken pushToken = pushTokenRepo.findByExpoPushToken(cleanToken)
                .orElseGet(() -> NotificationPushToken.builder()
                        .expoPushToken(cleanToken)
                        .build());

        pushToken.setClient(client);
        pushTokenRepo.save(pushToken);
    }

    @Override
    @Transactional
    public void unregisterToken(Client client, String token) {
        String cleanToken = token.trim();
        pushTokenRepo.findByExpoPushToken(cleanToken)
                .filter(pt -> pt.getClient().getId().equals(client.getId()))
                .ifPresent(pushTokenRepo::delete);
    }

    // ---------- AJOUTS (US 6.3) ----------

    @Override
    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> getNotificationsPage(Client client, int page, int size) {
        PageRequest pageable = PageRequest.of(
                Math.max(page, 0),
                Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")));

        Page<Notification> result = notificationRepo.findByClient_Id(client.getId(), pageable);

        return new PageResponse<>(
                result.getContent().stream().map(NotificationResponse::from).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages());
    }

    @Override
    @Transactional(readOnly = true)
    public NotificationResponse getById(Long notificationId, Client client) {
        return NotificationResponse.from(findOwned(notificationId, client));
    }

    @Override
    @Transactional(readOnly = true)
    public long countUnread(Client client) {
        return notificationRepo.countByClient_IdAndReadFalse(client.getId());
    }

    @Override
    @Transactional
    public int markAllAsRead(Client client) {
        return notificationRepo.markAllAsRead(client.getId());
    }

    @Override
    @Transactional
    public void delete(Long notificationId, Client client) {
        notificationRepo.delete(findOwned(notificationId, client));
    }

    /**
     * Envoie une push de test aux appareils du client connecté, en passant par le même
     * chemin que le scheduler (création de la Notification puis FCM). Utile pour les tests
     * de réception (premier plan, arrière-plan, application fermée).
     */
    @Override
    @Transactional
    public TestPushResponse sendTestNotification(Client client) {
        Notification notification = notificationRepo.save(Notification.builder()
                .client(client)
                .title("Notification de test")
                .body("Si vous voyez ce message, la réception des notifications fonctionne.")
                .pushStatus(PushStatus.PENDING)
                .build());

        // false : la fréquence est ignorée (un test part même en mode résumé),
        // mais si les notifications sont désactivées le statut sera SKIPPED_BY_PREFERENCE.
        dispatchService.deliver(notification, client, Map.of(
                "type", "TEST",
                "notificationId", notification.getId().toString()
        ), false);

        return new TestPushResponse(notification.getId(), notification.getPushStatus(), notification.getPushError());
    }

    // Une notification d'un autre client est traitée comme inexistante (404, pas 403)
    private Notification findOwned(Long notificationId, Client client) {
        return notificationRepo.findByIdAndClient_Id(notificationId, client.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification introuvable"));
    }
}
