package org.emsi.HabitFlowProject.facade;

import org.emsi.HabitFlowProject.controller.dto.NotificationResponse;
import org.emsi.HabitFlowProject.controller.dto.PushTokenRequest;
import org.emsi.HabitFlowProject.controller.facade.NotificationController;
import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.service.facade.NotificationInboxService;
import org.emsi.HabitFlowProject.testutil.TestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationControllerTest {

    @Mock
    private NotificationInboxService notificationInboxService;

    private NotificationController controller;
    private Client owner;

    @BeforeEach
    void setUp() {
        controller = new NotificationController(notificationInboxService);
        owner = TestData.client(1L, "owner@emsi.ma");
    }

    @Test
    void getNotifications_delegatesToService() {
        List<NotificationResponse> expected = List.of(new NotificationResponse(
                1L, "Rappel", "Body", UUID.randomUUID(), UUID.randomUUID(), false, LocalDateTime.now()));
        when(notificationInboxService.getNotifications(owner)).thenReturn(expected);

        ResponseEntity<List<NotificationResponse>> response = controller.getNotifications(owner);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isEqualTo(expected);
    }

    @Test
    void getUnreadNotifications_delegatesToService() {
        List<NotificationResponse> expected = List.of(new NotificationResponse(
                2L, "Rappel", "Body", UUID.randomUUID(), UUID.randomUUID(), false, LocalDateTime.now()));
        when(notificationInboxService.getUnreadNotifications(owner)).thenReturn(expected);

        ResponseEntity<List<NotificationResponse>> response = controller.getUnreadNotifications(owner);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isEqualTo(expected);
    }

    @Test
    void markAsRead_delegatesToService() {
        ResponseEntity<String> response = controller.markAsRead(5L, owner);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        verify(notificationInboxService).markAsRead(5L, owner);
    }

    @Test
    void registerToken_delegatesToService() {
        controller.registerToken(owner, new PushTokenRequest("fcm-token"));

        verify(notificationInboxService).registerToken(owner, "fcm-token");
    }

    @Test
    void unregisterToken_delegatesToService() {
        controller.unregisterToken(owner, new PushTokenRequest("fcm-token"));

        verify(notificationInboxService).unregisterToken(owner, "fcm-token");
    }

    @Test
    void preAuthorize_requiresClientAuthority() {
        PreAuthorize annotation = NotificationController.class.getAnnotation(PreAuthorize.class);

        assertThat(annotation).isNotNull();
        assertThat(annotation.value()).isEqualTo("hasAuthority('CLIENT')");
    }
}