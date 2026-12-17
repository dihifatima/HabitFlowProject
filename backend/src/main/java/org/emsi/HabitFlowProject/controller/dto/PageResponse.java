package org.emsi.HabitFlowProject.controller.dto;


import java.util.List;

public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {}