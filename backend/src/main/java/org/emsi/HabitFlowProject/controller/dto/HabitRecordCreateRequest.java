package org.emsi.HabitFlowProject.controller.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record HabitRecordCreateRequest(
        @NotNull LocalDate recordDate,
        @NotNull @PositiveOrZero @Digits(integer = 9, fraction = 3) BigDecimal quantity,
        @NotNull UUID clientKey,
        @NotBlank @Size(max = 64) String timeZone
) {
    @JsonAnySetter
    public void rejectUnknownField(String name, Object value) {
        throw new IllegalArgumentException("Champ non autorisé dans une demande de réalisation.");
    }
}
