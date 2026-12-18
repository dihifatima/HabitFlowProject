package org.emsi.HabitFlowProject.impl;

import org.emsi.HabitFlowProject.auth.local.AuthTokenService;
import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.enumeration.ClientStatus;
import org.emsi.HabitFlowProject.exception.ClientNotFoundException;
import org.emsi.HabitFlowProject.exception.ClientStatusException;
import org.emsi.HabitFlowProject.exception.RoleAssignmentException;
import org.emsi.HabitFlowProject.repo.ClientRepo;
import org.emsi.HabitFlowProject.role.Role;
import org.emsi.HabitFlowProject.role.RoleRepository;
import org.emsi.HabitFlowProject.service.impl.AdminRoleService;
import org.emsi.HabitFlowProject.testutil.TestData;
import org.emsi.HabitFlowProject.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AdminRoleServiceTest {

    @Mock private ClientRepo clientRepository;
    @Mock private RoleRepository roleRepository;
    @Mock private UserRepository userRepository;
    @Mock private AuthTokenService authTokenService;
    @InjectMocks private AdminRoleService service;

    private Client client;

    @BeforeEach
    void setUp() {
        client = TestData.client(1L, "a@test.com");
        when(clientRepository.findById(1L)).thenReturn(Optional.of(client));
        when(roleRepository.findByName("ADMIN")).thenReturn(Optional.of(TestData.role("ADMIN")));
        when(roleRepository.findByName("CLIENT")).thenReturn(Optional.of(TestData.role("CLIENT")));
        when(roleRepository.findByName("ROOT")).thenReturn(Optional.empty());
    }

    @Test
    void assignsRolesAndRevokesSessions() {
        service.updateRoles(1L, Set.of("CLIENT", "ADMIN"));

        assertThat(client.getRoles()).extracting(Role::getName)
                .containsExactlyInAnyOrder("CLIENT", "ADMIN");
        verify(authTokenService).revokeAllRefreshTokens(client);
    }

    @Test
    void refusesToRemoveTheLastAdministrator() {
        client.setRoles(List.of(TestData.role("ADMIN")));
        when(userRepository.countByRoles_Name("ADMIN")).thenReturn(1L);

        assertThatThrownBy(() -> service.updateRoles(1L, Set.of("CLIENT")))
                .isInstanceOf(RoleAssignmentException.class);
        verify(clientRepository, never()).save(any());
    }

    @Test
    void refusesUnknownRole() {
        assertThatThrownBy(() -> service.updateRoles(1L, Set.of("ROOT")))
                .isInstanceOf(RoleAssignmentException.class);
    }

    @Test
    void refusesArchivedClient() {
        client.setStatus(ClientStatus.ARCHIVED);

        assertThatThrownBy(() -> service.updateRoles(1L, Set.of("CLIENT")))
                .isInstanceOf(ClientStatusException.class);
    }

    @Test
    void canRevokeAdminWhenAnotherAdministratorRemains() {
        client.setRoles(List.of(TestData.role("ADMIN")));
        when(userRepository.countByRoles_Name("ADMIN")).thenReturn(2L);

        service.updateRoles(1L, Set.of("CLIENT"));

        assertThat(client.getRoles()).extracting(Role::getName).containsExactly("CLIENT");
        verify(clientRepository).save(client);
        verify(authTokenService).revokeAllRefreshTokens(client);
    }

    @Test
    void rejectsAMissingClientBeforeResolvingRolesOrRevokingTokens() {
        when(clientRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateRoles(99L, Set.of("CLIENT")))
                .isInstanceOf(ClientNotFoundException.class);
        verifyNoInteractions(roleRepository, authTokenService);
    }
}
