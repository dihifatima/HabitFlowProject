package org.emsi.HabitFlowProject.impl;

import org.emsi.HabitFlowProject.controller.dto.NotificationResponse;
import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.entity.Notification;
import org.emsi.HabitFlowProject.entity.NotificationPushToken;
import org.emsi.HabitFlowProject.repo.NotificationPushTokenRepo;
import org.emsi.HabitFlowProject.repo.NotificationRepo;
import org.emsi.HabitFlowProject.service.impl.NotificationInboxServiceImpl;
import org.emsi.HabitFlowProject.testutil.TestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class NotificationInboxServiceImplTest {

    @Mock
    private NotificationRepo notificationRepo;
    @Mock
    private NotificationPushTokenRepo pushTokenRepo;

    @InjectMocks
    private NotificationInboxServiceImpl service;

    private Client owner;
    private Client stranger;

    @BeforeEach
    void setUp() {
        owner = TestData.client(1L, "owner@emsi.ma");
        stranger = TestData.client(2L, "stranger@emsi.ma");
    }

    // ---------- getNotifications / getUnreadNotifications ----------

    @Test
    void getNotifications_mapsEntitiesToResponses() {
        UUID habitId = UUID.randomUUID();
        UUID reminderId = UUID.randomUUID();
        LocalDateTime createdAt = LocalDateTime.of(2026, 12, 17, 9, 0);
        Notification n = Notification.builder()
                .id(1L).client(owner).title("Rappel").body("Boire de l'eau")
                .habitId(habitId).reminderId(reminderId).read(false).createdAt(createdAt)
                .build();
        when(notificationRepo.findByClient_IdOrderByCreatedAtDesc(1L)).thenReturn(List.of(n));

        List<NotificationResponse> result = service.getNotifications(owner);

        assertThat(result).containsExactly(new NotificationResponse(
                1L, "Rappel", "Boire de l'eau", habitId, reminderId, false, createdAt));
    }

    @Test
    void getUnreadNotifications_returnsOnlyUnreadOnes() {
        Notification unread = Notification.builder()
                .id(2L).client(owner).title("T").body("B").read(false).build();
        when(notificationRepo.findByClient_IdAndReadFalseOrderByCreatedAtDesc(1L))
                .thenReturn(List.of(unread));

        List<NotificationResponse> result = service.getUnreadNotifications(owner);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).read()).isFalse();
    }

    // ---------- markAsRead ----------

    @Test
    void markAsRead_ownNotification_setsReadAndSaves() {
        Notification n = Notification.builder().id(5L).client(owner).read(false).build();
        when(notificationRepo.findById(5L)).thenReturn(Optional.of(n));

        service.markAsRead(5L, owner);

        assertThat(n.isRead()).isTrue();
        verify(notificationRepo).save(n);
    }

    @Test
    void markAsRead_unknownNotification_throws404() {
        when(notificationRepo.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.markAsRead(99L, owner))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));

        verify(notificationRepo, never()).save(any());
    }

    @Test
    void markAsRead_notificationOfSomeoneElse_throws403AndStaysUnread() {
        Notification n = Notification.builder().id(6L).client(stranger).read(false).build();
        when(notificationRepo.findById(6L)).thenReturn(Optional.of(n));

        assertThatThrownBy(() -> service.markAsRead(6L, owner))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));

        assertThat(n.isRead()).isFalse();
        verify(notificationRepo, never()).save(any());
    }

    // ---------- registerToken / unregisterToken ----------

    @Test
    void registerToken_newToken_trimsAndSavesForClient() {
        when(pushTokenRepo.findByExpoPushToken("tok-abc")).thenReturn(Optional.empty());

        service.registerToken(owner, "  tok-abc  ");

        ArgumentCaptor<NotificationPushToken> captor = ArgumentCaptor.forClass(NotificationPushToken.class);
        verify(pushTokenRepo).save(captor.capture());
        assertThat(captor.getValue().getExpoPushToken()).isEqualTo("tok-abc");
        assertThat(captor.getValue().getClient()).isSameAs(owner);
    }

    @Test
    void registerToken_existingToken_reassignsToCurrentClient() {
        NotificationPushToken existing = NotificationPushToken.builder()
                .id(10L).expoPushToken("tok-abc").client(stranger).build();
        when(pushTokenRepo.findByExpoPushToken("tok-abc")).thenReturn(Optional.of(existing));

        service.registerToken(owner, "tok-abc");

        assertThat(existing.getClient()).isSameAs(owner);
        verify(pushTokenRepo).save(existing);
    }

    @Test
    void unregisterToken_ownToken_deletesIt() {
        NotificationPushToken existing = NotificationPushToken.builder()
                .id(10L).expoPushToken("tok-abc").client(owner).build();
        when(pushTokenRepo.findByExpoPushToken("tok-abc")).thenReturn(Optional.of(existing));

        service.unregisterToken(owner, " tok-abc ");

        verify(pushTokenRepo).delete(existing);
    }

    @Test
    void unregisterToken_tokenOwnedBySomeoneElse_doesNotDelete() {
        NotificationPushToken existing = NotificationPushToken.builder()
                .id(10L).expoPushToken("tok-abc").client(stranger).build();
        when(pushTokenRepo.findByExpoPushToken("tok-abc")).thenReturn(Optional.of(existing));

        service.unregisterToken(owner, "tok-abc");

        verify(pushTokenRepo, never()).delete(any());
    }
}