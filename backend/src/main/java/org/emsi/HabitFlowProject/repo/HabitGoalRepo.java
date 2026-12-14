package org.emsi.HabitFlowProject.repo;

import org.emsi.HabitFlowProject.entity.HabitGoal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HabitGoalRepo extends JpaRepository<HabitGoal, UUID> {
    Optional<HabitGoal> findByHabit_IdAndValidFrom(UUID habitId, LocalDate validFrom);

    @Query("""
            select goal from HabitGoal goal join fetch goal.habit habit
            where habit.id in :habitIds and goal.validFrom = habit.startDate
            """)
    List<HabitGoal> findInitialGoals(@Param("habitIds") Collection<UUID> habitIds);

    @Modifying
    @Query("delete from HabitGoal goal where goal.habit.id = :habitId")
    void deleteAllByHabitId(@Param("habitId") UUID habitId);
}
