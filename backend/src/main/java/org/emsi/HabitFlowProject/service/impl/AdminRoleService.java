package org.emsi.HabitFlowProject.service.impl;

import lombok.RequiredArgsConstructor;
import org.emsi.HabitFlowProject.auth.local.AuthTokenService;
import org.emsi.HabitFlowProject.auth.local.MessageResponse;
import org.emsi.HabitFlowProject.controller.dto.RoleResponse;
import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.enumeration.ClientStatus;
import org.emsi.HabitFlowProject.exception.ClientNotFoundException;
import org.emsi.HabitFlowProject.exception.ClientStatusException;
import org.emsi.HabitFlowProject.exception.RoleAssignmentException;
import org.emsi.HabitFlowProject.repo.ClientRepo;
import org.emsi.HabitFlowProject.role.Role;
import org.emsi.HabitFlowProject.role.RoleRepository;
import org.emsi.HabitFlowProject.user.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@RequiredArgsConstructor
public class AdminRoleService {

    private static final Map<String, String> DESCRIPTIONS = Map.of(
            "ADMIN", "Administre les comptes, le référentiel et les rôles.",
            "CLIENT", "Utilisateur final du suivi d'habitudes.");

    private static final Map<String, List<String>> PERMISSIONS = Map.of(
            "ADMIN", List.of(
                    "Consulter et gérer les comptes utilisateurs",
                    "Gérer les catégories communes",
                    "Consulter les indicateurs globaux",
                    "Attribuer les rôles"),
            "CLIENT", List.of(
                    "Gérer ses habitudes, objectifs et réalisations",
                    "Gérer ses rappels et notifications",
                    "Consulter son tableau de bord personnel"));

    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final ClientRepo clientRepository;
    private final AuthTokenService authTokenService;

    @Transactional(readOnly = true)
    public List<RoleResponse> getRoles() {
        return roleRepository.findAll().stream()
                .sorted(Comparator.comparing(Role::getName))
                .map(r -> new RoleResponse(
                        r.getName(),
                        DESCRIPTIONS.getOrDefault(r.getName(), ""),
                        PERMISSIONS.getOrDefault(r.getName(), List.of()),
                        userRepository.countByRoles_Name(r.getName())))
                .toList();
    }

    @Transactional
    public MessageResponse updateRoles(Long clientId, Set<String> names) {
        Client client = clientRepository.findById(clientId)
                .orElseThrow(() -> new ClientNotFoundException(clientId));
        if (client.getStatus() == ClientStatus.ARCHIVED) {
            throw new ClientStatusException("Cannot change the roles of an archived client");
        }

        List<Role> roles = new ArrayList<>();
        for (String name : names) {
            roles.add(roleRepository.findByName(name)
                    .orElseThrow(() -> new RoleAssignmentException("Unknown role: " + name)));
        }

        boolean wasAdmin = client.getRoles() != null
                && client.getRoles().stream().anyMatch(r -> "ADMIN".equals(r.getName()));
        if (wasAdmin && !names.contains("ADMIN") && userRepository.countByRoles_Name("ADMIN") <= 1) {
            throw new RoleAssignmentException("At least one administrator must remain");
        }

        client.setRoles(roles);
        clientRepository.save(client);
        authTokenService.revokeAllRefreshTokens(client);
        return new MessageResponse("Roles updated successfully");
    }
}