package org.emsi.HabitFlowProject.controller.dto;

// AdminClientResponse.java

import lombok.Builder;
import org.emsi.HabitFlowProject.enumeration.ClientStatus;
import java.time.LocalDateTime;

@Builder
public record AdminClientResponse(
        Long id,
        String firstname,
        String lastname,
        String email,
        boolean enabled,          // email activé ou non
        ClientStatus status,
        LocalDateTime blockedAt,
        String blockReason,
        LocalDateTime archivedAt
) {}
