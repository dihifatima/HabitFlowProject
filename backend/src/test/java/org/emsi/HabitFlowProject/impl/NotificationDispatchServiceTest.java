package org.emsi.HabitFlowProject.impl;

import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.entity.Notification;
import org.emsi.HabitFlowProject.enumeration.NotificationFrequency;
import org.emsi.HabitFlowProject.enumeration.PushStatus;
import org.emsi.HabitFlowProject.repo.NotificationRepo;
import org.emsi.HabitFlowProject.service.facade.PushNotificationService;
import org.emsi.HabitFlowProject.service.impl.NotificationDispatchService;
import org.emsi.HabitFlowProject.testutil.TestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class NotificationDispatchServiceTest {

    private static final Map<String, String> DATA = Map.of("type", "HABIT_REMINDER");

    @Mock
    private NotificationRepo notificationRepo;
    @Mock
    private PushNotificationService pushNotificationService;

    private NotificationDispatchService service;
    private Client client;
    private Notification notification;

    @BeforeEach
    void setUp() {
        service = new NotificationDispatchService(notificationRepo, pushNotificationService);
        // NB : Client.notificationsEnabled vaut false par défaut
        client = TestData.client(1L, "fatima@emsi.ma");
        notification = Notification.builder().id(10L).client(client).build();
    }

    private void configure(boolean enabled, NotificationFrequency frequency) {
        client.setNotificationsEnabled(enabled);
        client.setNotificationFrequency(frequency);
    }

    private void assertSkippedByPreference() {
        assertThat(notification.getPushStatus()).isEqualTo(PushStatus.SKIPPED_BY_PREFERENCE);
        verify(notificationRepo).save(notification);
        verifyNoInteractions(pushNotificationService);
    }

    private void assertPushed() {
        verify(pushNotificationService).sendToClientDevices(notification, DATA);
        verify(notificationRepo, never()).save(notification);
        assertThat(notification.getPushStatus()).isEqualTo(PushStatus.PENDING);
    }

    @Test
    void deliver_notificationsDisabled_respectFrequencyTrue_skipsByPreference() {
        configure(false, NotificationFrequency.REALTIME);

        service.deliver(notification, client, DATA, true);

        assertSkippedByPreference();
    }

    @Test
    void deliver_notificationsDisabled_respectFrequencyFalse_skipsByPreference() {
        configure(false, NotificationFrequency.REALTIME);

        service.deliver(notification, client, DATA, false);

        assertSkippedByPreference();
    }

    @Test
    void deliver_enabledRealtime_respectFrequency_sendsPush() {
        configure(true, NotificationFrequency.REALTIME);

        service.deliver(notification, client, DATA, true);

        assertPushed();
    }

    @Test
    void deliver_enabledNullFrequency_respectFrequency_treatedAsRealtime() {
        configure(true, null);

        service.deliver(notification, client, DATA, true);

        assertPushed();
    }

    @Test
    void deliver_enabledDailySummary_respectFrequency_skipsByPreference() {
        configure(true, NotificationFrequency.DAILY_SUMMARY);

        service.deliver(notification, client, DATA, true);

        assertSkippedByPreference();
    }

    @Test
    void deliver_enabledWeeklySummary_respectFrequency_skipsByPreference() {
        configure(true, NotificationFrequency.WEEKLY_SUMMARY);

        service.deliver(notification, client, DATA, true);

        assertSkippedByPreference();
    }

    @Test
    void deliver_enabledDailySummary_ignoreFrequency_sendsPush() {
        // Résumés et notifications de test : seule l'activation compte
        configure(true, NotificationFrequency.DAILY_SUMMARY);

        service.deliver(notification, client, DATA, false);

        assertPushed();
    }
}
