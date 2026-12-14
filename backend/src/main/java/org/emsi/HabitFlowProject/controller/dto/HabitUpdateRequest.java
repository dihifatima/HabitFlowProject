package org.emsi.HabitFlowProject.controller.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record HabitUpdateRequest(
        @NotBlank @Size(max = 90) String title,
        @Size(max = 400) String description,
        @NotNull @Positive Long categoryId
) {
    @JsonAnySetter
    public void rejectUnknownField(String name, Object value) {
        throw new IllegalArgumentException("Champ non autorisé à la modification d’une habitude.");
    }
}
