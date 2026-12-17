package org.emsi.HabitFlowProject.controller.dto;
import jakarta.validation.constraints.Size;

public record BlockClientRequest(@Size(max = 255) String reason) {}
