package org.emsi.HabitFlowProject.controller.dto;

import org.springframework.data.domain.Page;

import java.util.List;

public record HabitRecordPageResponse(
        List<HabitRecordResponse> items,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
    public static HabitRecordPageResponse from(Page<HabitRecordResponse> page) {
        return new HabitRecordPageResponse(page.getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }
}
