package org.emsi.HabitFlowProject.controller.dto;

import org.emsi.HabitFlowProject.entity.Reminder;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public record ReminderResponse(
        UUID id,
        UUID habitId,
        LocalTime reminderTime,
        List<DayOfWeek> daysOfWeek,
        String timeZone,
        boolean enabled,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static ReminderResponse from(Reminder r) {
        return new ReminderResponse(r.getId(), r.getHabit().getId(), r.getReminderTime(),
                r.getDaysOfWeek().stream().sorted().toList(), r.getTimeZone(),
                r.isEnabled(), r.getCreatedAt(), r.getUpdatedAt());
    }
}