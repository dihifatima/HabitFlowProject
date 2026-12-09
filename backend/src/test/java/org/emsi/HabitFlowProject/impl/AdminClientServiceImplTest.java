package org.emsi.HabitFlowProject.impl;

import org.emsi.HabitFlowProject.auth.local.AuthTokenService;
import org.emsi.HabitFlowProject.auth.local.MessageResponse;
import org.emsi.HabitFlowProject.controller.dto.AdminClientResponse;
import org.emsi.HabitFlowProject.controller.dto.PageResponse;
import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.enumeration.ClientStatus;
import org.emsi.HabitFlowProject.exception.ClientNotFoundException;
import org.emsi.HabitFlowProject.exception.ClientStatusException;
import org.emsi.HabitFlowProject.repo.ClientRepo;
import org.emsi.HabitFlowProject.service.impl.AdminClientServiceImpl;
import org.emsi.HabitFlowProject.testutil.TestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AdminClientServiceImplTest {

    @Mock
    private ClientRepo clientRepository;
    @Mock
    private AuthTokenService authTokenService;

    @InjectMocks
    private AdminClientServiceImpl service;

    private Client client;

    @BeforeEach
    void setUp() {
        client = TestData.client(1L, "fatima@emsi.ma");
        when(clientRepository.findById(1L)).thenReturn(Optional.of(client));
        when(clientRepository.findById(99L)).thenReturn(Optional.empty());
    }

    // =====================================================================
    // getClients
    // =====================================================================

    private void stubEmptySearch() {
        when(clientRepository.search(any(), anyString(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 10), 0));
    }

    private Pageable capturedPageable() {
        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(clientRepository).search(any(), anyString(), captor.capture());
        return captor.getValue();
    }

    @Test
    void getClients_nullSearch_isReplacedByEmptyTermAndStatusIsForwarded() {
        stubEmptySearch();

        service.getClients(ClientStatus.BLOCKED, null, 0, 10);

        verify(clientRepository).search(eq(ClientStatus.BLOCKED), eq(""), any(Pageable.class));
    }

    @Test
    void getClients_search_isTrimmedAndLowerCased() {
        stubEmptySearch();

        service.getClients(null, "  FaTiMa  ", 0, 10);

        verify(clientRepository).search(isNull(), eq("fatima"), any(Pageable.class));
    }

    @Test
    void getClients_sortsByIdDescending() {
        stubEmptySearch();

        service.getClients(null, null, 0, 10);

        Sort.Order order = capturedPageable().getSort().getOrderFor("id");
        assertThat(order).isNotNull();
        assertThat(order.getDirection()).isEqualTo(Sort.Direction.DESC);
    }

    @ParameterizedTest(name = "page={0}, size={1} -> page={2}, size={3}")
    @CsvSource({
            "0,   10,  0, 10",   // valeurs normales
            "3,   25,  3, 25",
            "-1,  10,  0, 10",   // page négative ramenée à 0
            "0,   0,   0, 1",    // taille minimale = 1
            "0,   -5,  0, 1",
            "0,   100, 0, 100",  // limite haute incluse
            "0,   101, 0, 100",  // plafonnée à 100
            "2,   5000, 2, 100"
    })
    void getClients_pagingParametersAreClamped(int page, int size, int expectedPage, int expectedSize) {
        stubEmptySearch();

        service.getClients(null, null, page, size);

        Pageable pageable = capturedPageable();
        assertThat(pageable.getPageNumber()).isEqualTo(expectedPage);
        assertThat(pageable.getPageSize()).isEqualTo(expectedSize);
    }

    @Test
    void getClients_mapsPageMetadataAndClientFields() {
        LocalDateTime blockedAt = LocalDateTime.of(2026, 12, 1, 10, 30);
        Client blocked = TestData.client(2L, "blocked@emsi.ma");
        blocked.setStatus(ClientStatus.BLOCKED);
        blocked.setBlockedAt(blockedAt);
        blocked.setBlockReason("spam");

        PageRequest pageable = PageRequest.of(1, 10);
        when(clientRepository.search(any(), anyString(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(client, blocked), pageable, 25));

        PageResponse<AdminClientResponse> result = service.getClients(null, null, 1, 10);

        assertThat(result.page()).isEqualTo(1);
        assertThat(result.size()).isEqualTo(10);
        assertThat(result.totalElements()).isEqualTo(25);
        assertThat(result.totalPages()).isEqualTo(3);
        assertThat(result.content()).hasSize(2);

        AdminClientResponse first = result.content().get(0);
        assertThat(first.id()).isEqualTo(1L);
        assertThat(first.firstname()).isEqualTo("Fatima");
        assertThat(first.lastname()).isEqualTo("Dihi");
        assertThat(first.email()).isEqualTo("fatima@emsi.ma");
        assertThat(first.enabled()).isTrue();
        assertThat(first.status()).isEqualTo(ClientStatus.ACTIVE);
        assertThat(first.blockedAt()).isNull();

        AdminClientResponse second = result.content().get(1);
        assertThat(second.status()).isEqualTo(ClientStatus.BLOCKED);
        assertThat(second.blockedAt()).isEqualTo(blockedAt);
        assertThat(second.blockReason()).isEqualTo("spam");
    }

    @Test
    void getClients_legacyClientWithNullStatus_isExposedAsActive() {
        client.setStatus(null);
        when(clientRepository.search(any(), anyString(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(client), PageRequest.of(0, 10), 1));

        PageResponse<AdminClientResponse> result = service.getClients(null, null, 0, 10);

        assertThat(result.content().get(0).status()).isEqualTo(ClientStatus.ACTIVE);
    }

    // =====================================================================
    // blockClient
    // =====================================================================

    @Test
    void blockClient_activeClient_isBlockedWithReasonAndSessionsRevoked() {
        LocalDateTime before = LocalDateTime.now().minusSeconds(1);

        MessageResponse result = service.blockClient(1L, "Comportement abusif");

        assertThat(client.getStatus()).isEqualTo(ClientStatus.BLOCKED);
        assertThat(client.getBlockReason()).isEqualTo("Comportement abusif");
        assertThat(client.getBlockedAt()).isAfterOrEqualTo(before);
        assertThat(result.message()).isEqualTo("Client blocked successfully");
        verify(clientRepository).save(client);
        verify(authTokenService).revokeAllRefreshTokens(client);
    }

    @Test
    void blockClient_withoutReason_isAllowed() {
        service.blockClient(1L, null);

        assertThat(client.getStatus()).isEqualTo(ClientStatus.BLOCKED);
        assertThat(client.getBlockReason()).isNull();
    }

    @Test
    void blockClient_archivedClient_throwsAndChangesNothing() {
        client.setStatus(ClientStatus.ARCHIVED);

        assertThatThrownBy(() -> service.blockClient(1L, "x"))
                .isInstanceOf(ClientStatusException.class)
                .hasMessage("Cannot block an archived client");

        assertThat(client.getStatus()).isEqualTo(ClientStatus.ARCHIVED);
        verify(clientRepository, never()).save(any());
        verifyNoInteractions(authTokenService);
    }

    @Test
    void blockClient_alreadyBlocked_throwsAndDoesNotRevokeAgain() {
        client.setStatus(ClientStatus.BLOCKED);

        assertThatThrownBy(() -> service.blockClient(1L, "x"))
                .isInstanceOf(ClientStatusException.class)
                .hasMessage("Client is already blocked");

        verify(clientRepository, never()).save(any());
        verifyNoInteractions(authTokenService);
    }

    @Test
    void blockClient_unknownClient_throwsNotFound() {
        assertThatThrownBy(() -> service.blockClient(99L, "x"))
                .isInstanceOf(ClientNotFoundException.class)
                .hasMessage("Client not found with id 99");

        verifyNoInteractions(authTokenService);
    }

    // =====================================================================
    // unblockClient
    // =====================================================================

    @Test
    void unblockClient_blockedClient_becomesActiveAndBlockInfoIsCleared() {
        client.setStatus(ClientStatus.BLOCKED);
        client.setBlockedAt(LocalDateTime.now());
        client.setBlockReason("spam");

        MessageResponse result = service.unblockClient(1L);

        assertThat(client.getStatus()).isEqualTo(ClientStatus.ACTIVE);
        assertThat(client.getBlockedAt()).isNull();
        assertThat(client.getBlockReason()).isNull();
        assertThat(result.message()).isEqualTo("Client unblocked successfully");
        verify(clientRepository).save(client);
        // débloquer ne touche pas aux sessions : elles ont déjà été révoquées au blocage
        verifyNoInteractions(authTokenService);
    }

    @Test
    void unblockClient_activeClient_throwsNotBlocked() {
        assertThatThrownBy(() -> service.unblockClient(1L))
                .isInstanceOf(ClientStatusException.class)
                .hasMessage("Client is not blocked");

        verify(clientRepository, never()).save(any());
    }

    @Test
    void unblockClient_archivedClient_throwsNotBlockedAndStaysArchived() {
        client.setStatus(ClientStatus.ARCHIVED);

        assertThatThrownBy(() -> service.unblockClient(1L))
                .isInstanceOf(ClientStatusException.class)
                .hasMessage("Client is not blocked");

        assertThat(client.getStatus()).isEqualTo(ClientStatus.ARCHIVED);
    }

    @Test
    void unblockClient_unknownClient_throwsNotFound() {
        assertThatThrownBy(() -> service.unblockClient(99L))
                .isInstanceOf(ClientNotFoundException.class);
    }

    // =====================================================================
    // archiveClient
    // =====================================================================

    @Test
    void archiveClient_activeClient_isArchivedAndSessionsRevoked() {
        LocalDateTime before = LocalDateTime.now().minusSeconds(1);

        MessageResponse result = service.archiveClient(1L);

        assertThat(client.getStatus()).isEqualTo(ClientStatus.ARCHIVED);
        assertThat(client.getArchivedAt()).isAfterOrEqualTo(before);
        assertThat(result.message()).isEqualTo("Client archived successfully");
        verify(clientRepository).save(client);
        verify(authTokenService).revokeAllRefreshTokens(client);
    }

    @Test
    void archiveClient_blockedClient_canBeArchived() {
        client.setStatus(ClientStatus.BLOCKED);

        service.archiveClient(1L);

        assertThat(client.getStatus()).isEqualTo(ClientStatus.ARCHIVED);
    }

    @Test
    void archiveClient_alreadyArchived_throws() {
        client.setStatus(ClientStatus.ARCHIVED);

        assertThatThrownBy(() -> service.archiveClient(1L))
                .isInstanceOf(ClientStatusException.class)
                .hasMessage("Client is already archived");

        verify(clientRepository, never()).save(any());
        verifyNoInteractions(authTokenService);
    }

    @Test
    void archiveClient_unknownClient_throwsNotFound() {
        assertThatThrownBy(() -> service.archiveClient(99L))
                .isInstanceOf(ClientNotFoundException.class);

        verifyNoInteractions(authTokenService);
    }
}
