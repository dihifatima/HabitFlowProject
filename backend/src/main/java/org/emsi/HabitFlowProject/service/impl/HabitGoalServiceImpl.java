package org.emsi.HabitFlowProject.service.impl;

import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.emsi.HabitFlowProject.controller.dto.HabitGoalWriteRequest;
import org.emsi.HabitFlowProject.controller.dto.HabitResponse.Goal;
import org.emsi.HabitFlowProject.entity.Habit;
import org.emsi.HabitFlowProject.entity.HabitGoal;
import org.emsi.HabitFlowProject.enumeration.HabitFrequency;
import org.emsi.HabitFlowProject.exception.HabitGoalConflictException;
import org.emsi.HabitFlowProject.exception.HabitGoalNotFoundException;
import org.emsi.HabitFlowProject.exception.HabitNotFoundException;
import org.emsi.HabitFlowProject.repo.HabitGoalRepo;
import org.emsi.HabitFlowProject.repo.HabitRepo;
import org.emsi.HabitFlowProject.service.facade.HabitGoalService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class HabitGoalServiceImpl implements HabitGoalService {
    private final HabitRepo habits;
    private final HabitGoalRepo goals;

    @Override
    @Transactional(readOnly = true)
    public List<Goal> getHistory(Long ownerId, UUID habitId) {
        requireOwnedHabit(ownerId, habitId);
        return goals.findByHabit_IdOrderByValidFromAsc(habitId).stream().map(Goal::from).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Goal getApplicable(Long ownerId, UUID habitId, LocalDate date) {
        Habit habit = requireOwnedHabit(ownerId, habitId);
        if (date.isBefore(habit.getStartDate())
                || (habit.getArchivedOn() != null && !date.isBefore(habit.getArchivedOn()))) {
            throw new HabitGoalNotFoundException();
        }
        return goals.findApplicable(habitId, date).map(Goal::from).orElseThrow(HabitGoalNotFoundException::new);
    }

    @Override
    @Transactional
    public Goal schedule(Long ownerId, UUID habitId, HabitGoalWriteRequest request) {
        Habit habit = habits.findOwnedForUpdate(habitId, ownerId).orElseThrow(HabitNotFoundException::new);
        requireActive(habit);
        LocalDate today = HabitDates.today(request.timeZone());
        if (goals.existsByHabit_IdAndValidFromAfter(habitId, today)) {
            throw new HabitGoalConflictException("GOAL_ALREADY_SCHEDULED", "Une cible future existe déjà.");
        }

        LocalDate validFrom = nextPeriod(habit, today);
        if (validFrom.isBefore(habit.getStartDate())) {
            throw new ValidationException("La nouvelle période précède le début de l’habitude.");
        }
        HabitGoal replacement = new HabitGoal(habit, request.target(), validFrom, null);
        goals.findApplicable(habitId, validFrom).ifPresent(previous -> {
            replacement.replaceAtStart(previous);
            // PostgreSQL vérifie les chevauchements avant d'accepter la nouvelle ligne.
            goals.flush();
        });
        return Goal.from(goals.saveAndFlush(replacement));
    }

    @Override
    @Transactional
    public Goal updateScheduled(Long ownerId, UUID goalId, HabitGoalWriteRequest request) {
        HabitGoal goal = lockOwnedGoal(ownerId, goalId);
        if (!goal.getValidFrom().isAfter(HabitDates.today(request.timeZone()))) {
            throw new HabitGoalConflictException("GOAL_NOT_FUTURE", "Seule une cible future peut être modifiée.");
        }
        goal.updateTarget(request.target());
        return Goal.from(goal);
    }

    @Override
    @Transactional
    public void cancelOrClose(Long ownerId, UUID goalId, String timeZone) {
        HabitGoal goal = lockOwnedGoal(ownerId, goalId);
        LocalDate today = HabitDates.today(timeZone);
        if (goal.getValidFrom().isAfter(today)) {
            cancelScheduled(goal);
            return;
        }
        LocalDate existingEnd = goal.getValidUntil();
        if (existingEnd != null && !existingEnd.isAfter(today)) {
            throw new HabitGoalConflictException("GOAL_HISTORICAL", "Une cible déjà terminée reste dans l’historique.");
        }

        LocalDate boundary = nextPeriod(goal.getHabit(), today);
        if (existingEnd != null) {
            // A later cancellation must preserve this explicit closure.
            goals.findByHabit_IdAndValidFrom(goal.getHabit().getId(), existingEnd)
                    .filter(successor -> goal.getId().equals(successor.getReplacedGoalId()))
                    .ifPresent(HabitGoal::forgetReplacement);
        }
        if (existingEnd == null || boundary.isBefore(existingEnd)) {
            goal.closeAt(boundary);
        }
    }

    private void cancelScheduled(HabitGoal goal) {
        UUID previousId = goal.getReplacedGoalId();
        goals.delete(goal);
        if (previousId != null) {
            // Remove the replacement before re-expanding the preceding interval.
            goals.flush();
            HabitGoal previous = goals.findByIdAndHabit_Id(previousId, goal.getHabit().getId()).orElseThrow();
            goal.restorePreviousEnd(previous);
        }
    }

    private HabitGoal lockOwnedGoal(Long ownerId, UUID goalId) {
        UUID habitId = goals.findOwnedHabitId(goalId, ownerId)
                .orElseThrow(HabitGoalServiceImpl::missingGoal);
        Habit habit = habits.findOwnedForUpdate(habitId, ownerId)
                .orElseThrow(HabitGoalServiceImpl::missingGoal);
        HabitGoal goal = goals.findByIdAndHabit_Id(goalId, habitId)
                .orElseThrow(HabitGoalServiceImpl::missingGoal);
        requireActive(habit);
        return goal;
    }

    private static HabitGoalNotFoundException missingGoal() {
        return new HabitGoalNotFoundException("Cette cible est inaccessible ou absente.");
    }

    private static void requireActive(Habit habit) {
        if (habit.getArchivedOn() != null) {
            throw new HabitGoalConflictException("HABIT_ARCHIVED", "Cette habitude est archivée.");
        }
    }

    private static LocalDate nextPeriod(Habit habit, LocalDate today) {
        return habit.getFrequency() == HabitFrequency.WEEKLY
                ? today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
                : today.plusDays(1);
    }

    private Habit requireOwnedHabit(Long ownerId, UUID habitId) {
        return habits.findByIdAndOwner_Id(habitId, ownerId).orElseThrow(HabitNotFoundException::new);
    }
}
