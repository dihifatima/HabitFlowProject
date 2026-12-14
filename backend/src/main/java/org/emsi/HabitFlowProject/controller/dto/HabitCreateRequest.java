package org.emsi.HabitFlowProject.controller.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.emsi.HabitFlowProject.enumeration.HabitFrequency;

import java.math.BigDecimal;
import java.time.LocalDate;

public record HabitCreateRequest(
        @NotBlank @Size(max = 90) String title,
        @Size(max = 400) String description,
        @NotNull @Positive Long categoryId,
        @NotBlank @Size(max = 16) String unit,
        @NotNull HabitFrequency frequency,
        @NotNull LocalDate startDate,
        @NotNull @DecimalMin(value = "0", inclusive = false)
        @Digits(integer = 9, fraction = 3) BigDecimal initialTarget
) {
    @JsonAnySetter
    public void rejectUnknownField(String name, Object value) {
        throw new IllegalArgumentException("Champ non autorisé à la création d’une habitude.");
    }
}
