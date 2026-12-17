package org.emsi.HabitFlowProject.controller.dto;

import org.emsi.HabitFlowProject.entity.Habit;
import org.emsi.HabitFlowProject.entity.HabitGoal;
import org.emsi.HabitFlowProject.enumeration.HabitFrequency;
import org.emsi.HabitFlowProject.enumeration.HabitState;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

public record HabitResponse(
        UUID id,
        String title,
        String description,
        VisibleCategoryResponse category,
        String unit,
        HabitFrequency frequency,
        LocalDate startDate,
        LocalDate archivedOn,
        HabitState state,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        Goal initialGoal
) {
    public record Goal(UUID id, BigDecimal target, LocalDate validFrom, LocalDate validUntil) {
        public static Goal from(HabitGoal goal) {
            return new Goal(goal.getId(), goal.getTarget(), goal.getValidFrom(), goal.getValidUntil());
        }
    }

    public static HabitResponse from(Habit habit, HabitGoal goal) {
        Goal initialGoal = goal == null ? null : Goal.from(goal);
        return new HabitResponse(habit.getId(), habit.getTitle(), habit.getDescription(),
                VisibleCategoryResponse.from(habit.getCategory()), habit.getUnit(), habit.getFrequency(),
                habit.getStartDate(), habit.getArchivedOn(), habit.getState(),
                habit.getCreatedAt(), habit.getUpdatedAt(), initialGoal);
    }
}
