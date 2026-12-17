package org.emsi.HabitFlowProject.repo;

import org.emsi.HabitFlowProject.entity.HabitRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface HabitRecordRepo extends JpaRepository<HabitRecord, UUID>, JpaSpecificationExecutor<HabitRecord> {
    Optional<HabitRecord> findByHabit_IdAndClientKey(UUID habitId, UUID clientKey);

    @Query("select r.habit.id from HabitRecord r where r.id = :recordId and r.habit.owner.id = :ownerId")
    Optional<UUID> findOwnedHabitId(@Param("recordId") UUID recordId, @Param("ownerId") Long ownerId);

    Optional<HabitRecord> findByIdAndHabit_Id(UUID recordId, UUID habitId);
}
