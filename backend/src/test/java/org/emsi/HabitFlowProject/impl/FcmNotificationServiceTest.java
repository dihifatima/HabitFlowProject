package org.emsi.HabitFlowProject.impl;

import com.google.firebase.FirebaseApp;
import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.entity.Notification;
import org.emsi.HabitFlowProject.entity.NotificationPushToken;
import org.emsi.HabitFlowProject.enumeration.PushStatus;
import org.emsi.HabitFlowProject.repo.NotificationPushTokenRepo;
import org.emsi.HabitFlowProject.repo.NotificationRepo;
import org.emsi.HabitFlowProject.service.impl.FcmNotificationService;
import org.emsi.HabitFlowProject.testutil.TestData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FcmNotificationServiceTest {

    @Mock
    private NotificationPushTokenRepo pushTokenRepo;
    @Mock
    private NotificationRepo notificationRepo;

    @InjectMocks
    private FcmNotificationService service;

    @Test
    void sendToClientDevices_noDevices_marksSkippedNoDevice() {
        Client owner = TestData.client(1L, "fatima@emsi.ma");
        Notification notification = Notification.builder().id(10L).client(owner).build();
        when(pushTokenRepo.findByClient_Id(1L)).thenReturn(List.of());

        service.sendToClientDevices(notification, Map.of());

        assertThat(notification.getPushStatus()).isEqualTo(PushStatus.SKIPPED_NO_DEVICE);
        verify(notificationRepo).save(notification);
    }

    @Test
    void sendToClientDevices_firebaseNotInitialized_marksFailed() {
        Client owner = TestData.client(1L, "fatima@emsi.ma");
        Notification notification = Notification.builder().id(11L).client(owner).build();
        NotificationPushToken device = NotificationPushToken.builder()
                .id(1L).client(owner).expoPushToken("tok-1").build();
        when(pushTokenRepo.findByClient_Id(1L)).thenReturn(List.of(device));

        try (MockedStatic<FirebaseApp> firebaseAppMock = mockStatic(FirebaseApp.class)) {
            firebaseAppMock.when(FirebaseApp::getApps).thenReturn(List.of());

            service.sendToClientDevices(notification, Map.of());
        }

        assertThat(notification.getPushStatus()).isEqualTo(PushStatus.FAILED);
        assertThat(notification.getPushError()).isEqualTo("FirebaseApp non initialisé");
        verify(notificationRepo).save(notification);
    }

    @Test
    void sendToClientDevices_onlyBlankTokens_marksSkippedNoDevice() {
        Client owner = TestData.client(1L, "fatima@emsi.ma");
        Notification notification = Notification.builder().id(12L).client(owner).build();
        NotificationPushToken blankDevice = NotificationPushToken.builder()
                .id(2L).client(owner).expoPushToken("   ").build();
        when(pushTokenRepo.findByClient_Id(1L)).thenReturn(List.of(blankDevice));

        try (MockedStatic<FirebaseApp> firebaseAppMock = mockStatic(FirebaseApp.class)) {
            firebaseAppMock.when(FirebaseApp::getApps).thenReturn(List.of(org.mockito.Mockito.mock(FirebaseApp.class)));

            service.sendToClientDevices(notification, Map.of());
        }

        assertThat(notification.getPushStatus()).isEqualTo(PushStatus.SKIPPED_NO_DEVICE);
        verify(notificationRepo).save(notification);
    }
}