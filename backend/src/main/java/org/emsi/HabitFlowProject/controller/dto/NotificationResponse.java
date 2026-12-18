package org.emsi.HabitFlowProject.controller.dto;

import org.emsi.HabitFlowProject.entity.Notification;

import java.time.LocalDateTime;
import java.util.UUID;

public record NotificationResponse(
        Long id,
        String title,
        String body,
        UUID habitId,
        UUID reminderId,
        boolean read,
        LocalDateTime createdAt
) {
    public static NotificationResponse from(Notification n) {
        return new NotificationResponse(
                n.getId(),
                n.getTitle(),
                n.getBody(),
                n.getHabitId(),
                n.getReminderId(),
                n.isRead(),
                n.getCreatedAt()
        );
    }
}