// service/impl/AdminClientServiceImpl.java
package org.emsi.HabitFlowProject.service.impl;

import lombok.RequiredArgsConstructor;
import org.emsi.HabitFlowProject.auth.local.AuthTokenService;
import org.emsi.HabitFlowProject.auth.local.MessageResponse;
import org.emsi.HabitFlowProject.controller.dto.AdminClientResponse;
import org.emsi.HabitFlowProject.controller.dto.PageResponse;
import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.enumeration.ClientStatus;
import org.emsi.HabitFlowProject.exception.ClientNotFoundException;
import org.emsi.HabitFlowProject.exception.ClientStatusException;
import org.emsi.HabitFlowProject.repo.ClientRepo;
import org.emsi.HabitFlowProject.role.Role;
import org.emsi.HabitFlowProject.service.facade.AdminClientService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AdminClientServiceImpl implements AdminClientService {

    private final ClientRepo clientRepository;
    private final AuthTokenService authTokenService;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AdminClientResponse> getClients(ClientStatus status, String search, int page, int size) {
        String term = search == null ? "" : search.trim().toLowerCase();
        Pageable pageable = PageRequest.of(
                Math.max(page, 0),
                Math.min(Math.max(size, 1), 100),
                Sort.by("id").descending());

        Page<Client> result = clientRepository.search(status, term, pageable);

        return new PageResponse<>(
                result.getContent().stream().map(this::toResponse).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages());
    }

    @Override
    @Transactional(readOnly = true)
    public AdminClientResponse getClient(Long id) {
        return toResponse(findClient(id));
    }

    @Override
    @Transactional
    public MessageResponse blockClient(Long id, String reason) {
        Client client = findClient(id);

        if (client.getStatus() == ClientStatus.ARCHIVED) {
            throw new ClientStatusException("Cannot block an archived client");
        }
        if (client.getStatus() == ClientStatus.BLOCKED) {
            throw new ClientStatusException("Client is already blocked");
        }

        client.setStatus(ClientStatus.BLOCKED);
        client.setBlockedAt(LocalDateTime.now(ZoneId.systemDefault()));
        client.setBlockReason(reason);
        clientRepository.save(client);

        // Même logique que resetPassword : on coupe toutes les sessions actives
        authTokenService.revokeAllRefreshTokens(client);

        return new MessageResponse("Client blocked successfully");
    }

    @Override
    @Transactional
    public MessageResponse unblockClient(Long id) {
        Client client = findClient(id);

        if (client.getStatus() != ClientStatus.BLOCKED) {
            throw new ClientStatusException("Client is not blocked");
        }

        client.setStatus(ClientStatus.ACTIVE);
        client.setBlockedAt(null);
        client.setBlockReason(null);
        clientRepository.save(client);

        return new MessageResponse("Client unblocked successfully");
    }

    @Override
    @Transactional
    public MessageResponse archiveClient(Long id) {
        Client client = findClient(id);

        if (client.getStatus() == ClientStatus.ARCHIVED) {
            throw new ClientStatusException("Client is already archived");
        }

        client.setStatus(ClientStatus.ARCHIVED);
        client.setArchivedAt(LocalDateTime.now(ZoneId.systemDefault()));
        clientRepository.save(client);

        authTokenService.revokeAllRefreshTokens(client);

        return new MessageResponse("Client archived successfully");
    }

    private Client findClient(Long id) {
        return clientRepository.findById(id)
                .orElseThrow(() -> new ClientNotFoundException(id));
    }

    private AdminClientResponse toResponse(Client c) {
        return AdminClientResponse.builder()
                .id(c.getId())
                .firstname(c.getFirstname())
                .lastname(c.getLastname())
                .email(c.getEmail())
                .enabled(c.isEnabled())
                .status(c.getStatus() == null ? ClientStatus.ACTIVE : c.getStatus())
                .roles(c.getRoles() == null ? List.of() : c.getRoles().stream().map(Role::getName).toList())
                .createdAt(c.getCreatedAt())
                .lastActiveAt(c.getLastActiveAt())
                .blockedAt(c.getBlockedAt())
                .blockReason(c.getBlockReason())
                .archivedAt(c.getArchivedAt())
                .build();
    }
}
