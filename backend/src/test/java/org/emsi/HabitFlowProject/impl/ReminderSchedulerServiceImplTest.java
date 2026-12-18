package org.emsi.HabitFlowProject.impl;

import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.entity.Habit;
import org.emsi.HabitFlowProject.entity.Notification;
import org.emsi.HabitFlowProject.entity.Reminder;
import org.emsi.HabitFlowProject.enumeration.PushStatus;
import org.emsi.HabitFlowProject.repo.NotificationRepo;
import org.emsi.HabitFlowProject.repo.ReminderRepo;
import org.emsi.HabitFlowProject.service.impl.NotificationDispatchService;
import org.emsi.HabitFlowProject.service.impl.ReminderSchedulerServiceImpl;
import org.emsi.HabitFlowProject.testutil.TestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReminderSchedulerServiceImplTest {

    private static final String TZ = "UTC";

    @Mock
    private ReminderRepo reminderRepo;
    @Mock
    private NotificationRepo notificationRepo;
    @Mock
    private NotificationDispatchService dispatchService;

    private ReminderSchedulerServiceImpl service;
    private Client owner;

    @BeforeEach
    void setUp() {
        service = new ReminderSchedulerServiceImpl(reminderRepo, notificationRepo, dispatchService);
        owner = TestData.client(1L, "fatima@emsi.ma");
    }

    // ---------- helpers ----------

    private ZonedDateTime nowInTz() {
        return ZonedDateTime.now(ZoneId.of(TZ)).truncatedTo(ChronoUnit.MINUTES);
    }

    /** Les ids (UUID) sont générés par JPA : en test unitaire on doit les poser à la main. */
    private Habit habit(String title) {
        Habit habit = Habit.builder().title(title).owner(owner).build();
        ReflectionTestUtils.setField(habit, "id", UUID.randomUUID());
        return habit;
    }

    private Reminder reminder(Habit habit, DayOfWeek day, LocalTime time) {
        Reminder reminder = Reminder.builder()
                .habit(habit)
                .timeZone(TZ)
                .daysOfWeek(Set.of(day))
                .reminderTime(time)
                .enabled(true)
                .build();
        ReflectionTestUtils.setField(reminder, "id", UUID.randomUUID());
        return reminder;
    }

    private Reminder dueReminder(Habit habit) {
        ZonedDateTime now = nowInTz();
        return reminder(habit, now.getDayOfWeek(), now.toLocalTime());
    }

    /** Simule l'IDENTITY de la base : save() renvoie la notification avec un id. */
    private void stubSaveAssignsId(long id) {
        when(notificationRepo.save(any(Notification.class))).thenAnswer(inv -> {
            Notification n = inv.getArgument(0);
            n.setId(id);
            return n;
        });
    }

    // ---------- tests ----------

    @Test
    void processDueReminders_matchingDayAndMinute_savesNotificationAndDelegatesToDispatch() {
        Habit habit = habit("Lire");
        Reminder reminder = dueReminder(habit);
        when(reminderRepo.findAllActiveForScheduling()).thenReturn(List.of(reminder));
        stubSaveAssignsId(42L);

        service.processDueReminders();

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepo).save(captor.capture());
        Notification saved = captor.getValue();
        assertThat(saved.getClient()).isSameAs(owner);
        assertThat(saved.getTitle()).isEqualTo("Rappel : Lire");
        assertThat(saved.getBody()).contains("Lire");
        assertThat(saved.getHabitId()).isEqualTo(habit.getId());
        assertThat(saved.getReminderId()).isEqualTo(reminder.getId());
        assertThat(saved.getPushStatus()).isEqualTo(PushStatus.PENDING);

        // respectFrequency = true : un rappel d'habitude n'est poussé qu'en mode REALTIME
        verify(dispatchService).deliver(eq(saved), eq(owner), eq(Map.of(
                "type", "HABIT_REMINDER",
                "notificationId", "42",
                "habitId", habit.getId().toString(),
                "reminderId", reminder.getId().toString()
        )), eq(true));
    }

    @Test
    void processDueReminders_wrongDay_skipsNotificationAndDispatch() {
        ZonedDateTime now = nowInTz();
        Reminder reminder = reminder(habit("Lire"), now.getDayOfWeek().plus(1), now.toLocalTime());
        when(reminderRepo.findAllActiveForScheduling()).thenReturn(List.of(reminder));

        service.processDueReminders();

        verify(notificationRepo, never()).save(any());
        verifyNoInteractions(dispatchService);
    }

    @Test
    void processDueReminders_wrongTime_skipsNotificationAndDispatch() {
        ZonedDateTime now = nowInTz();
        Reminder reminder = reminder(habit("Lire"), now.getDayOfWeek(), now.toLocalTime().plusMinutes(5));
        when(reminderRepo.findAllActiveForScheduling()).thenReturn(List.of(reminder));

        service.processDueReminders();

        verify(notificationRepo, never()).save(any());
        verifyNoInteractions(dispatchService);
    }

    @Test
    void processDueReminders_noActiveReminders_doesNothing() {
        when(reminderRepo.findAllActiveForScheduling()).thenReturn(List.of());

        service.processDueReminders();

        verifyNoInteractions(notificationRepo, dispatchService);
    }

    @Test
    void processDueReminders_dispatchFails_continuesWithNextReminder() {
        Reminder first = dueReminder(habit("Lire"));
        Reminder second = dueReminder(habit("Marcher"));
        when(reminderRepo.findAllActiveForScheduling()).thenReturn(List.of(first, second));
        stubSaveAssignsId(7L);
        doThrow(new RuntimeException("FCM down"))
                .when(dispatchService).deliver(any(Notification.class), any(Client.class), anyMap(), anyBoolean());

        service.processDueReminders();

        // Une erreur sur le premier rappel ne doit pas empêcher le traitement du second
        verify(notificationRepo, times(2)).save(any(Notification.class));
        verify(dispatchService, times(2))
                .deliver(any(Notification.class), any(Client.class), anyMap(), eq(true));
    }
}