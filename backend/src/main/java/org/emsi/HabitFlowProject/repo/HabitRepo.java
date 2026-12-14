package org.emsi.HabitFlowProject.repo;

import jakarta.persistence.LockModeType;
import org.emsi.HabitFlowProject.entity.Habit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface HabitRepo extends JpaRepository<Habit, UUID>, JpaSpecificationExecutor<Habit> {
    @Override
    @EntityGraph(attributePaths = "category")
    Page<Habit> findAll(Specification<Habit> specification, Pageable pageable);

    @EntityGraph(attributePaths = "category")
    Optional<Habit> findByIdAndOwner_Id(UUID id, Long ownerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select h from Habit h where h.id = :id and h.owner.id = :ownerId")
    Optional<Habit> findOwnedForUpdate(@Param("id") UUID id, @Param("ownerId") Long ownerId);

    boolean existsByCategory_Id(Long categoryId);
}
