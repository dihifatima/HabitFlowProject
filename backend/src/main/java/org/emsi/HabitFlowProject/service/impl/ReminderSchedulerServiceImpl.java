package org.emsi.HabitFlowProject.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.entity.Habit;
import org.emsi.HabitFlowProject.entity.Notification;
import org.emsi.HabitFlowProject.entity.Reminder;
import org.emsi.HabitFlowProject.enumeration.PushStatus;
import org.emsi.HabitFlowProject.repo.NotificationRepo;
import org.emsi.HabitFlowProject.repo.ReminderRepo;
import org.emsi.HabitFlowProject.service.facade.ReminderSchedulerService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReminderSchedulerServiceImpl implements ReminderSchedulerService {

    private final ReminderRepo reminderRepo;
    private final NotificationRepo notificationRepo;
    private final NotificationDispatchService dispatchService; // MODIFIÉ (US 6.6) : remplace PushNotificationService

    @Override
    @Scheduled(cron = "0 * * * * *")
    public void processDueReminders() {
        Instant now = Instant.now();
        List<Reminder> activeReminders = reminderRepo.findAllActiveForScheduling();
        log.info("Scheduler tick {} : {} rappel(s) actif(s)", now, activeReminders.size());

        for (Reminder reminder : activeReminders) {
            boolean due = shouldTriggerNow(reminder, now);
            log.info("  rappel {} tz={} heure={} jours={} due={}",
                    reminder.getId(), reminder.getTimeZone(),
                    reminder.getReminderTime(), reminder.getDaysOfWeek(), due);
            try {
                if (!due) {
                    continue;
                }

                Habit habit = reminder.getHabit();
                Client client = habit.getOwner();
                Notification notification = Notification.builder()
                        .client(client)
                        .title("Rappel : " + habit.getTitle())
                        .body("Il est temps de réaliser votre habitude \"" + habit.getTitle() + "\".")
                        .reminderId(reminder.getId())
                        .habitId(habit.getId())
                        .pushStatus(PushStatus.PENDING)
                        .build();

                // La notification est TOUJOURS enregistrée (boîte de réception)
                notification = notificationRepo.save(notification);

                // Les préférences (activation, fréquence) décident si la push part
                dispatchService.deliver(notification, client, Map.of(
                        "type", "HABIT_REMINDER",
                        "notificationId", notification.getId().toString(), // AJOUT (US 6.3)
                        "habitId", habit.getId().toString(),
                        "reminderId", reminder.getId().toString()
                ), true);
            } catch (Exception e) {
                log.error("Erreur lors du traitement du rappel {} : {}", reminder.getId(), e.getMessage(), e);
            }
        }
    }

    private boolean shouldTriggerNow(Reminder reminder, Instant now) {
        ZonedDateTime localNow = now.atZone(ZoneId.of(reminder.getTimeZone()));
        return reminder.getDaysOfWeek().contains(localNow.getDayOfWeek())
                && localNow.toLocalTime().truncatedTo(ChronoUnit.MINUTES)
                .equals(reminder.getReminderTime().truncatedTo(ChronoUnit.MINUTES));
    }
}
