package org.emsi.HabitFlowProject.controller.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.Set;

public record UpdateRolesRequest(@NotEmpty Set<String> roles) {}