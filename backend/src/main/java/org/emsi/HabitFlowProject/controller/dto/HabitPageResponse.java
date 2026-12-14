package org.emsi.HabitFlowProject.controller.dto;

import org.springframework.data.domain.Page;

import java.util.List;

public record HabitPageResponse(
        List<HabitResponse> items,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
    public static HabitPageResponse from(Page<HabitResponse> page) {
        return new HabitPageResponse(page.getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }
}
