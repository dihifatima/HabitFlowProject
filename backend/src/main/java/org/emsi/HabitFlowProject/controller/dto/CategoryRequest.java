package org.emsi.HabitFlowProject.controller.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CategoryRequest(
        @NotBlank(message = "Le nom est obligatoire")
        @Size(max = 100)
        String name,

        @Size(max = 50)
        String icon
) {}