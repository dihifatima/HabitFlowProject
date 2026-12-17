package org.emsi.HabitFlowProject.controller.dto;

import lombok.Builder;
import org.emsi.HabitFlowProject.enumeration.ClientStatus;

import java.time.LocalDateTime;
import java.util.List;

@Builder
public record AdminClientResponse(
        Long id,
        String firstname,
        String lastname,
        String email,
        boolean enabled,
        ClientStatus status,
        List<String> roles,
        LocalDateTime createdAt,
        LocalDateTime lastActiveAt,
        LocalDateTime blockedAt,
        String blockReason,
        LocalDateTime archivedAt
) {}