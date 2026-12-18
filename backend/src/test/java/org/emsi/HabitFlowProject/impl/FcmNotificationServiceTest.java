package org.emsi.HabitFlowProject.impl;

import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.BatchResponse;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.MulticastMessage;
import com.google.firebase.messaging.SendResponse;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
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
            firebaseAppMock.when(FirebaseApp::getApps).thenReturn(List.of(mock(FirebaseApp.class)));

            service.sendToClientDevices(notification, Map.of());
        }

        assertThat(notification.getPushStatus()).isEqualTo(PushStatus.SKIPPED_NO_DEVICE);
        verify(notificationRepo).save(notification);
    }

    @Test
    void partialDeliveryRemovesInvalidDevicesButKeepsRetryableOnes() throws Exception {
        Client owner = TestData.client(1L, "owner@example.test");
        NotificationPushToken skipped = device(owner, 1L, null);
        NotificationPushToken delivered = device(owner, 2L, "delivered");
        NotificationPushToken unregistered = device(owner, 3L, "unregistered");
        NotificationPushToken invalid = device(owner, 4L, "invalid");
        NotificationPushToken unavailable = device(owner, 5L, "unavailable");
        NotificationPushToken unknown = device(owner, 6L, "unknown");
        when(pushTokenRepo.findByClient_Id(1L))
                .thenReturn(List.of(skipped, delivered, unregistered, invalid, unavailable, unknown));
        BatchResponse batch = batch(1, 4, List.of(success(),
                failure(MessagingErrorCode.UNREGISTERED), failure(MessagingErrorCode.INVALID_ARGUMENT),
                failure(MessagingErrorCode.UNAVAILABLE), mock(SendResponse.class)));
        FirebaseMessaging messaging = mock(FirebaseMessaging.class);
        when(messaging.sendEachForMulticast(any(MulticastMessage.class))).thenReturn(batch);
        Notification notification = notification(owner);

        send(notification, messaging);

        assertThat(notification.getPushStatus()).isEqualTo(PushStatus.SENT);
        assertThat(notification.getSentAt()).isNotNull();
        assertThat(notification.getPushError()).isEqualTo("4 appareil(s) en échec");
        verify(pushTokenRepo).delete(unregistered);
        verify(pushTokenRepo).delete(invalid);
        verify(pushTokenRepo, never()).delete(delivered);
        verify(pushTokenRepo, never()).delete(unavailable);
        verify(pushTokenRepo, never()).delete(unknown);
        verify(pushTokenRepo, never()).delete(skipped);
        verify(notificationRepo).save(notification);
    }

    @Test
    void successfulDeliveryClearsThePreviousError() throws Exception {
        Client owner = TestData.client(1L, "owner@example.test");
        when(pushTokenRepo.findByClient_Id(1L)).thenReturn(List.of(device(owner, 1L, "valid")));
        FirebaseMessaging messaging = mock(FirebaseMessaging.class);
        BatchResponse batch = batch(1, 0, List.of(success()));
        when(messaging.sendEachForMulticast(any(MulticastMessage.class))).thenReturn(batch);
        Notification notification = notification(owner);
        notification.setPushError("previous attempt failed");

        send(notification, messaging);

        assertThat(notification.getPushStatus()).isEqualTo(PushStatus.SENT);
        assertThat(notification.getSentAt()).isNotNull();
        assertThat(notification.getPushError()).isNull();
        verify(notificationRepo).save(notification);
    }

    @Test
    void rejectedBatchRecordsFailureWithoutDeletingRetryableDevice() throws Exception {
        Client owner = TestData.client(1L, "owner@example.test");
        NotificationPushToken device = device(owner, 1L, "valid");
        when(pushTokenRepo.findByClient_Id(1L)).thenReturn(List.of(device));
        FirebaseMessaging messaging = mock(FirebaseMessaging.class);
        BatchResponse batch = batch(0, 1, List.of(failure(MessagingErrorCode.UNAVAILABLE)));
        when(messaging.sendEachForMulticast(any(MulticastMessage.class))).thenReturn(batch);
        Notification notification = notification(owner);

        send(notification, messaging);

        assertThat(notification.getPushStatus()).isEqualTo(PushStatus.FAILED);
        assertThat(notification.getSentAt()).isNull();
        assertThat(notification.getPushError()).isEqualTo("Échec sur tous les appareils (1)");
        verify(pushTokenRepo, never()).delete(device);
        verify(notificationRepo).save(notification);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(ints = {20, 750})
    void transportFailureStoresAnErrorWithinTheDatabaseLimit(Integer errorLength) throws Exception {
        Client owner = TestData.client(1L, "owner@example.test");
        when(pushTokenRepo.findByClient_Id(1L)).thenReturn(List.of(device(owner, 1L, "valid")));
        FirebaseMessaging messaging = mock(FirebaseMessaging.class);
        FirebaseMessagingException exception = mock(FirebaseMessagingException.class);
        if (errorLength != null) {
            when(exception.getMessage()).thenReturn("x".repeat(errorLength));
        }
        when(messaging.sendEachForMulticast(any(MulticastMessage.class))).thenThrow(exception);
        Notification notification = notification(owner);

        send(notification, messaging);

        assertThat(notification.getPushStatus()).isEqualTo(PushStatus.FAILED);
        assertThat(notification.getSentAt()).isNull();
        assertThat(notification.getPushError())
                .isEqualTo(errorLength == null ? null : "x".repeat(Math.min(500, errorLength)));
        verify(notificationRepo).save(notification);
    }

    private void send(Notification notification, FirebaseMessaging messaging) {
        try (MockedStatic<FirebaseApp> firebase = mockStatic(FirebaseApp.class);
             MockedStatic<FirebaseMessaging> fcm = mockStatic(FirebaseMessaging.class)) {
            firebase.when(FirebaseApp::getApps).thenReturn(List.of(mock(FirebaseApp.class)));
            fcm.when(FirebaseMessaging::getInstance).thenReturn(messaging);
            service.sendToClientDevices(notification, Map.of("type", "REMINDER"));
        }
    }

    private static Notification notification(Client owner) {
        return Notification.builder().id(10L).client(owner).title("Reminder").body("Time to log a habit").build();
    }

    private static NotificationPushToken device(Client owner, long id, String token) {
        return NotificationPushToken.builder().id(id).client(owner).expoPushToken(token).build();
    }

    private static BatchResponse batch(int successful, int failed, List<SendResponse> responses) {
        BatchResponse batch = mock(BatchResponse.class);
        when(batch.getSuccessCount()).thenReturn(successful);
        when(batch.getFailureCount()).thenReturn(failed);
        when(batch.getResponses()).thenReturn(responses);
        return batch;
    }

    private static SendResponse success() {
        SendResponse response = mock(SendResponse.class);
        when(response.isSuccessful()).thenReturn(true);
        return response;
    }

    private static SendResponse failure(MessagingErrorCode code) {
        FirebaseMessagingException exception = mock(FirebaseMessagingException.class);
        when(exception.getMessagingErrorCode()).thenReturn(code);
        SendResponse response = mock(SendResponse.class);
        when(response.getException()).thenReturn(exception);
        return response;
    }
}
