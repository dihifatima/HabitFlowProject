package org.emsi.HabitFlowProject.controller.dto;

import java.time.LocalDate;
import java.util.List;

public record AdminStatsResponse(
        long totalUsers,
        long activeUsers,
        long inactiveUsers,
        long newLast7Days,
        long newLast30Days,
        long commonCategories,
        List<DailyCount> registrationsLast7Days
) {
    public record DailyCount(LocalDate date, long count) {}
}