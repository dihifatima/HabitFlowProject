package org.emsi.HabitFlowProject.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.entity.Notification;
import org.emsi.HabitFlowProject.enumeration.ClientStatus;
import org.emsi.HabitFlowProject.enumeration.NotificationFrequency;
import org.emsi.HabitFlowProject.enumeration.PushStatus;
import org.emsi.HabitFlowProject.repo.ClientRepo;
import org.emsi.HabitFlowProject.repo.NotificationRepo;
import org.emsi.HabitFlowProject.repo.ReminderRepo;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Envoie les résumés (US 6.6) aux clients qui ont choisi DAILY_SUMMARY ou WEEKLY_SUMMARY.
 *
 * Heure : 08:00 locale (propriété app.notifications.summary-hour), dans le fuseau des rappels du
 * client ; à défaut, dans app.notifications.default-zone. Le résumé hebdomadaire part le lundi.
 * Un résumé n'est créé que s'il y a eu au moins un rappel sur la période (pas de push vide).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationSummaryScheduler {

    private final ClientRepo clientRepo;
    private final ReminderRepo reminderRepo;
    private final NotificationRepo notificationRepo;
    private final NotificationDispatchService dispatchService;

    @Value("${app.notifications.summary-hour:8}")
    private int summaryHour;

    @Value("${app.notifications.default-zone:Africa/Casablanca}")
    private String defaultZone;

    @Scheduled(cron = "0 * * * * *")
    public void sendDueSummaries() {
        List<Client> recipients = clientRepo.findSummaryRecipients(
                ClientStatus.ACTIVE,
                EnumSet.of(NotificationFrequency.DAILY_SUMMARY, NotificationFrequency.WEEKLY_SUMMARY));
        if (recipients.isEmpty()) {
            return;
        }

        Instant now = Instant.now();
        Map<Long, String> zones = loadZones();

        for (Client client : recipients) {
            try {
                ZonedDateTime local = now.atZone(zoneOf(zones.get(client.getId())));
                if (local.getHour() != summaryHour || local.getMinute() != 0) {
                    continue;
                }
                boolean weekly = client.getNotificationFrequency() == NotificationFrequency.WEEKLY_SUMMARY;
                if (weekly && local.getDayOfWeek() != DayOfWeek.MONDAY) {
                    continue;
                }
                sendSummary(client, weekly);
            } catch (Exception e) {
                log.error("Erreur lors de l'envoi du résumé au client {} : {}", client.getId(), e.getMessage(), e);
            }
        }
    }

    private void sendSummary(Client client, boolean weekly) {
        LocalDateTime since = LocalDateTime.now().minusDays(weekly ? 7 : 1);
        long count = notificationRepo.countByClient_IdAndReminderIdIsNotNullAndCreatedAtAfter(client.getId(), since);
        if (count == 0) {
            return;
        }

        String title = weekly ? "Résumé de la semaine" : "Résumé du jour";
        String period = weekly ? "7 derniers jours" : "dernières 24 heures";
        String body = "Vous avez eu " + count + " rappel" + (count > 1 ? "s" : "") + " sur les " + period + ".";

        Notification notification = notificationRepo.save(Notification.builder()
                .client(client)
                .title(title)
                .body(body)
                .pushStatus(PushStatus.PENDING)
                .build());

        dispatchService.deliver(notification, client, Map.of(
                "type", weekly ? "WEEKLY_SUMMARY" : "DAILY_SUMMARY",
                "notificationId", notification.getId().toString()
        ), false);
    }

    // Une seule requête pour tous les clients (évite une requête par client et par minute)
    private Map<Long, String> loadZones() {
        Map<Long, String> zones = new HashMap<>();
        for (Object[] row : reminderRepo.findOwnerTimeZones()) {
            zones.put((Long) row[0], (String) row[1]);
        }
        return zones;
    }

    private ZoneId zoneOf(String zone) {
        try {
            return ZoneId.of(zone != null ? zone : defaultZone);
        } catch (DateTimeException e) {
            return ZoneId.of("UTC");
        }
    }
}
