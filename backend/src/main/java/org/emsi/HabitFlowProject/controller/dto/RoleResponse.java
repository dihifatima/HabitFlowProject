package org.emsi.HabitFlowProject.controller.dto;

import java.util.List;

public record RoleResponse(String name, String description, List<String> permissions, long userCount) {}