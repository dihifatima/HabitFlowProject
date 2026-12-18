package org.emsi.HabitFlowProject.controller.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Set;

public record ReminderRequest(
        @NotNull LocalTime reminderTime,
        @NotEmpty Set<@NotNull DayOfWeek> daysOfWeek,
        @NotBlank @Size(max = 64) String timeZone,
        Boolean enabled
) {
    @JsonAnySetter
    public void rejectUnknownField(String name, Object value) {
        throw new IllegalArgumentException("Champ non autorisé pour un rappel.");
    }
}