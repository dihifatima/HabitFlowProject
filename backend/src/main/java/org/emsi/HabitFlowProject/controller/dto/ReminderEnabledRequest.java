package org.emsi.HabitFlowProject.controller.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.NotNull;

public record ReminderEnabledRequest(@NotNull Boolean enabled) {
    @JsonAnySetter
    public void rejectUnknownField(String name, Object value) {
        throw new IllegalArgumentException("Champ non autorisé pour un rappel.");
    }
}