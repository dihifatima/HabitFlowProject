package org.emsi.HabitFlowProject.impl;

import org.emsi.HabitFlowProject.controller.dto.NotificationPreferencesRequest;
import org.emsi.HabitFlowProject.controller.dto.NotificationPreferencesResponse;
import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.enumeration.NotificationFrequency;
import org.emsi.HabitFlowProject.exception.ClientNotFoundException;
import org.emsi.HabitFlowProject.repo.ClientRepo;
import org.emsi.HabitFlowProject.service.impl.NotificationPreferenceServiceImpl;
import org.emsi.HabitFlowProject.testutil.TestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationPreferenceServiceImplTest {

    @Mock
    private ClientRepo clients;

    private NotificationPreferenceServiceImpl service;
    private Client client;

    @BeforeEach
    void setUp() {
        service = new NotificationPreferenceServiceImpl(clients);
        client = TestData.client(1L, "fatima@emsi.ma");
    }

    @Test
    void get_returnsCurrentPreferences() {
        client.setNotificationsEnabled(true);
        client.setNotificationFrequency(NotificationFrequency.WEEKLY_SUMMARY);
        when(clients.findById(1L)).thenReturn(Optional.of(client));

        NotificationPreferencesResponse response = service.get(1L);

        assertThat(response).isEqualTo(
                new NotificationPreferencesResponse(true, NotificationFrequency.WEEKLY_SUMMARY));
    }

    @Test
    void get_nullFrequency_defaultsToRealtime() {
        client.setNotificationsEnabled(false);
        client.setNotificationFrequency(null);
        when(clients.findById(1L)).thenReturn(Optional.of(client));

        NotificationPreferencesResponse response = service.get(1L);

        assertThat(response.notificationFrequency()).isEqualTo(NotificationFrequency.REALTIME);
        assertThat(response.notificationsEnabled()).isFalse();
    }

    @Test
    void get_unknownClient_throwsClientNotFound() {
        when(clients.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(99L))
                .isInstanceOf(ClientNotFoundException.class)
                .hasMessageContaining("99");
    }

    @Test
    void update_appliesRequestSavesAndReturnsResponse() {
        when(clients.findById(1L)).thenReturn(Optional.of(client));
        when(clients.save(client)).thenReturn(client);

        NotificationPreferencesResponse response = service.update(1L,
                new NotificationPreferencesRequest(true, NotificationFrequency.DAILY_SUMMARY));

        assertThat(client.isNotificationsEnabled()).isTrue();
        assertThat(client.getNotificationFrequency()).isEqualTo(NotificationFrequency.DAILY_SUMMARY);
        assertThat(response).isEqualTo(
                new NotificationPreferencesResponse(true, NotificationFrequency.DAILY_SUMMARY));
        verify(clients).save(client);
    }

    @Test
    void update_unknownClient_throwsAndDoesNotSave() {
        when(clients.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(99L,
                new NotificationPreferencesRequest(true, NotificationFrequency.REALTIME)))
                .isInstanceOf(ClientNotFoundException.class);

        verify(clients, never()).save(any());
    }
}
