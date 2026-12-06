package org.emsi.HabitFlowProject.controller.facade;

import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.entity.Notification;
import org.emsi.HabitFlowProject.repo.NotificationRepo;
import org.emsi.HabitFlowProject.testutil.TestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class NotificationControllerTest {

    @Mock
    private NotificationRepo notificationRepo;

    private NotificationController controller;
    private Client owner;
    private Authentication auth;

    @BeforeEach
    void setUp() {
        controller = new NotificationController(notificationRepo);
        owner = TestData.client(1L, "owner@emsi.ma");
        auth = mock(Authentication.class);
        when(auth.getPrincipal()).thenReturn(owner);
    }

    @Test
    void getNotification_returnsOnlyTheCallersNotifications() {
        List<Notification> mine = List.of(Notification.builder().id(1L).client(owner).build());
        when(notificationRepo.findByClient_IdOrderByCreatedAtDesc(1L)).thenReturn(mine);

        ResponseEntity<List<Notification>> response = controller.getNotification(auth);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isEqualTo(mine);
    }

    @Test
    void getUnreadCountNotification_returnsUnreadOnes() {
        List<Notification> unread = List.of(Notification.builder().id(2L).client(owner).read(false).build());
        when(notificationRepo.findByClient_IdAndReadFalseOrderByCreatedAtDesc(1L)).thenReturn(unread);

        ResponseEntity<List<Notification>> response = controller.getUnreadCountNotification(auth);

        assertThat(response.getBody()).isEqualTo(unread);
    }

    @Test
    void markAsRead_ownNotification_setsReadAndSaves() {
        Notification notification = Notification.builder().id(5L).client(owner).build();
        when(notificationRepo.findById(5L)).thenReturn(Optional.of(notification));

        ResponseEntity<String> response = controller.markAsRead(5L, auth);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(notification.isRead()).isTrue();
        verify(notificationRepo).save(notification);
    }

    @Test
    void markAsRead_unknownNotification_returns404() {
        when(notificationRepo.findById(99L)).thenReturn(Optional.empty());

        ResponseEntity<String> response = controller.markAsRead(99L, auth);

        assertThat(response.getStatusCode().value()).isEqualTo(404);
        verify(notificationRepo, never()).save(any(Notification.class));
    }

    @Test
    void markAsRead_notificationOfSomeoneElse_returns403AndStaysUnread() {
        Client stranger = TestData.client(2L, "stranger@emsi.ma");
        Notification notification = Notification.builder().id(6L).client(stranger).build();
        when(notificationRepo.findById(6L)).thenReturn(Optional.of(notification));

        ResponseEntity<String> response = controller.markAsRead(6L, auth);

        assertThat(response.getStatusCode().value()).isEqualTo(403);
        assertThat(notification.isRead()).isFalse();
        verify(notificationRepo, never()).save(any(Notification.class));
    }
}
