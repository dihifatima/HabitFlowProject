package org.emsi.HabitFlowProject.impl;

import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.entity.Habit;
import org.emsi.HabitFlowProject.entity.Notification;
import org.emsi.HabitFlowProject.entity.Reminder;
import org.emsi.HabitFlowProject.enumeration.PushStatus;
import org.emsi.HabitFlowProject.repo.NotificationRepo;
import org.emsi.HabitFlowProject.repo.ReminderRepo;
import org.emsi.HabitFlowProject.service.facade.PushNotificationService;
import org.emsi.HabitFlowProject.service.impl.ReminderSchedulerServiceImpl;
import org.emsi.HabitFlowProject.testutil.TestData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReminderSchedulerServiceImplTest {

    @Mock
    private ReminderRepo reminderRepo;
    @Mock
    private NotificationRepo notificationRepo;
    @Mock
    private PushNotificationService pushNotificationService;

    @InjectMocks
    private ReminderSchedulerServiceImpl service;

    @Test
    void processDueReminders_matchingDayAndMinute_savesNotificationAndSendsPush() {
        String tz = "UTC";
        ZonedDateTime now = ZonedDateTime.now(ZoneId.of(tz)).truncatedTo(ChronoUnit.MINUTES);
        Client owner = TestData.client(1L, "fatima@emsi.ma");
        Habit habit = Habit.builder().title("Lire").owner(owner).build();
        Reminder reminder = Reminder.builder()
                .habit(habit)
                .timeZone(tz)
                .daysOfWeek(Set.of(now.getDayOfWeek()))
                .reminderTime(now.toLocalTime())
                .build();

        when(reminderRepo.findAllActiveForScheduling()).thenReturn(List.of(reminder));
        when(notificationRepo.save(any(Notification.class))).thenAnswer(inv -> inv.getArgument(0));

        service.processDueReminders();

        ArgumentCaptor<Notification> notifCaptor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepo).save(notifCaptor.capture());
        Notification saved = notifCaptor.getValue();
        assertThat(saved.getClient()).isSameAs(owner);
        assertThat(saved.getTitle()).contains("Lire");
        assertThat(saved.getHabitId()).isEqualTo(habit.getId());
        assertThat(saved.getReminderId()).isEqualTo(reminder.getId());
        assertThat(saved.getPushStatus()).isEqualTo(PushStatus.PENDING);

        verify(pushNotificationService).sendToClientDevices(eq(saved), eq(Map.of(
                "type", "HABIT_REMINDER",
                "habitId", habit.getId().toString(),
                "reminderId", reminder.getId().toString()
        )));
    }

    @Test
    void processDueReminders_wrongDay_skipsNotificationAndPush() {
        String tz = "UTC";
        ZonedDateTime now = ZonedDateTime.now(ZoneId.of(tz)).truncatedTo(ChronoUnit.MINUTES);
        DayOfWeek otherDay = now.getDayOfWeek().plus(1);
        Reminder reminder = Reminder.builder()
                .habit(Habit.builder().title("Lire").owner(TestData.client(1L, "a@emsi.ma")).build())
                .timeZone(tz)
                .daysOfWeek(Set.of(otherDay))
                .reminderTime(now.toLocalTime())
                .build();

        when(reminderRepo.findAllActiveForScheduling()).thenReturn(List.of(reminder));

        service.processDueReminders();

        verify(notificationRepo, never()).save(any());
        verifyNoInteractions(pushNotificationService);
    }

    @Test
    void processDueReminders_wrongTime_skipsNotificationAndPush() {
        String tz = "UTC";
        ZonedDateTime now = ZonedDateTime.now(ZoneId.of(tz)).truncatedTo(ChronoUnit.MINUTES);
        LocalTime otherTime = now.toLocalTime().plusMinutes(5);
        Reminder reminder = Reminder.builder()
                .habit(Habit.builder().title("Lire").owner(TestData.client(1L, "a@emsi.ma")).build())
                .timeZone(tz)
                .daysOfWeek(Set.of(now.getDayOfWeek()))
                .reminderTime(otherTime)
                .build();

        when(reminderRepo.findAllActiveForScheduling()).thenReturn(List.of(reminder));

        service.processDueReminders();

        verify(notificationRepo, never()).save(any());
        verifyNoInteractions(pushNotificationService);
    }
}