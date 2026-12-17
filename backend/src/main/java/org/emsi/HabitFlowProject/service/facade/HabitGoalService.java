package org.emsi.HabitFlowProject.service.facade;

import org.emsi.HabitFlowProject.controller.dto.HabitGoalWriteRequest;
import org.emsi.HabitFlowProject.controller.dto.HabitResponse.Goal;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface HabitGoalService {
    List<Goal> getHistory(Long ownerId, UUID habitId);

    Goal getApplicable(Long ownerId, UUID habitId, LocalDate date);

    Goal schedule(Long ownerId, UUID habitId, HabitGoalWriteRequest request);

    Goal updateScheduled(Long ownerId, UUID goalId, HabitGoalWriteRequest request);

    void cancelOrClose(Long ownerId, UUID goalId, String timeZone);
}
