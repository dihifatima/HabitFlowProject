package org.emsi.HabitFlowProject.impl;

import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.entity.Notification;
import org.emsi.HabitFlowProject.enumeration.ClientStatus;
import org.emsi.HabitFlowProject.enumeration.NotificationFrequency;
import org.emsi.HabitFlowProject.enumeration.PushStatus;
import org.emsi.HabitFlowProject.repo.ClientRepo;
import org.emsi.HabitFlowProject.repo.NotificationRepo;
import org.emsi.HabitFlowProject.repo.ReminderRepo;
import org.emsi.HabitFlowProject.service.impl.NotificationDispatchService;
import org.emsi.HabitFlowProject.service.impl.NotificationSummaryScheduler;
import org.emsi.HabitFlowProject.testutil.TestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.emsi.HabitFlowProject.enumeration.NotificationFrequency.DAILY_SUMMARY;
import static org.emsi.HabitFlowProject.enumeration.NotificationFrequency.WEEKLY_SUMMARY;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationSummarySchedulerTest {
    @Mock private ClientRepo clients;
    @Mock private ReminderRepo reminders;
    @Mock private NotificationRepo notifications;
    @Mock private NotificationDispatchService dispatch;
    @InjectMocks private NotificationSummaryScheduler scheduler;

    @BeforeEach
    void configureSchedule() {
        ReflectionTestUtils.setField(scheduler, "summaryHour", 8);
        ReflectionTestUtils.setField(scheduler, "defaultZone", "UTC");
    }

    @Test
    void skipsDatabaseWorkWhenThereAreNoRecipients() {
        recipients();

        runAt("2026-12-14T08:00:00Z");

        verifyNoInteractions(reminders, notifications, dispatch);
    }

    @Test
    void sendsDailyAndWeeklyCountsUsingLocalZonesAndSkipsEmptySummaries() {
        Client daily = recipient(1, DAILY_SUMMARY);
        Client weekly = recipient(2, WEEKLY_SUMMARY);
        Client differentHour = recipient(3, DAILY_SUMMARY);
        Client noReminders = recipient(4, DAILY_SUMMARY);
        recipients(daily, weekly, differentHour, noReminders);
        when(reminders.findOwnerTimeZones()).thenReturn(List.of(
                new Object[]{1L, "Europe/Paris"},
                new Object[]{2L, "Europe/Paris"},
                new Object[]{3L, "America/New_York"},
                new Object[]{4L, "Europe/Paris"}));
        when(notifications.countByClient_IdAndReminderIdIsNotNullAndCreatedAtAfter(eq(1L), any()))
                .thenReturn(1L);
        when(notifications.countByClient_IdAndReminderIdIsNotNullAndCreatedAtAfter(eq(2L), any()))
                .thenReturn(5L);
        when(notifications.save(any(Notification.class))).thenAnswer(call -> {
            Notification notification = call.getArgument(0);
            notification.setId(notification.getClient().getId() + 100);
            return notification;
        });
        LocalDateTime before = LocalDateTime.now();

        runAt("2026-12-14T07:00:00Z");

        LocalDateTime after = LocalDateTime.now();
        var since = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(notifications).countByClient_IdAndReminderIdIsNotNullAndCreatedAtAfter(eq(1L), since.capture());
        assertThat(since.getValue()).isBetween(before.minusDays(1), after.minusDays(1));
        verify(notifications).countByClient_IdAndReminderIdIsNotNullAndCreatedAtAfter(eq(2L), since.capture());
        assertThat(since.getValue()).isBetween(before.minusDays(7), after.minusDays(7));
        verify(notifications, never()).countByClient_IdAndReminderIdIsNotNullAndCreatedAtAfter(eq(3L), any());
        verify(notifications).countByClient_IdAndReminderIdIsNotNullAndCreatedAtAfter(eq(4L), any());
        var saved = ArgumentCaptor.forClass(Notification.class);
        verify(notifications, times(2)).save(saved.capture());
        Notification today = saved.getAllValues().get(0);
        Notification week = saved.getAllValues().get(1);
        assertThat(today.getTitle()).isEqualTo("Résumé du jour");
        assertThat(today.getBody()).contains("1 rappel sur les dernières 24 heures");
        assertThat(week.getTitle()).isEqualTo("Résumé de la semaine");
        assertThat(week.getBody()).contains("5 rappels sur les 7 derniers jours");
        assertThat(today.getPushStatus()).isEqualTo(PushStatus.PENDING);
        verify(dispatch).deliver(today, daily, Map.of("type", "DAILY_SUMMARY", "notificationId", "101"), false);
        verify(dispatch).deliver(week, weekly, Map.of("type", "WEEKLY_SUMMARY", "notificationId", "102"), false);
    }

    @Test
    void skipsWeeklySummariesOnOtherDaysAndContinuesAfterOneRecipientFails() {
        Client weekly = recipient(1, WEEKLY_SUMMARY);
        Client broken = recipient(2, DAILY_SUMMARY);
        Client next = recipient(3, DAILY_SUMMARY);
        recipients(weekly, broken, next);
        when(reminders.findOwnerTimeZones()).thenReturn(List.<Object[]>of(new Object[]{3L, "invalid/zone"}));
        when(notifications.countByClient_IdAndReminderIdIsNotNullAndCreatedAtAfter(eq(2L), any()))
                .thenReturn(1L);
        when(notifications.countByClient_IdAndReminderIdIsNotNullAndCreatedAtAfter(eq(3L), any()))
                .thenReturn(2L);
        when(notifications.save(any(Notification.class))).thenAnswer(call -> {
            Notification notification = call.getArgument(0);
            notification.setId(notification.getClient().getId());
            return notification;
        });
        doThrow(new IllegalStateException("Dispatch failed"))
                .when(dispatch).deliver(any(Notification.class), eq(broken), any(), eq(false));

        runAt("2026-12-15T08:00:00Z");

        verify(notifications, never()).countByClient_IdAndReminderIdIsNotNullAndCreatedAtAfter(eq(1L), any());
        verify(dispatch).deliver(any(Notification.class), eq(next),
                eq(Map.of("type", "DAILY_SUMMARY", "notificationId", "3")), eq(false));
    }

    @Test
    void skipsRecipientsOutsideTheStartOfTheScheduledHour() {
        recipients(recipient(1, DAILY_SUMMARY));

        runAt("2026-12-14T08:01:00Z");

        verifyNoInteractions(notifications, dispatch);
    }

    private void recipients(Client... clientsForSummary) {
        when(clients.findSummaryRecipients(ClientStatus.ACTIVE, EnumSet.of(DAILY_SUMMARY, WEEKLY_SUMMARY)))
                .thenReturn(List.of(clientsForSummary));
    }

    private static Client recipient(long id, NotificationFrequency frequency) {
        Client client = TestData.client(id, "client-" + id + "@example.test");
        client.setNotificationFrequency(frequency);
        return client;
    }

    private void runAt(String value) {
        Instant instant = Instant.parse(value);
        try (MockedStatic<Instant> clock = mockStatic(Instant.class, CALLS_REAL_METHODS)) {
            clock.when(Instant::now).thenReturn(instant);
            scheduler.sendDueSummaries();
        }
    }
}
