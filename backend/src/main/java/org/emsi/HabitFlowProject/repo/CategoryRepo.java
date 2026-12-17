package org.emsi.HabitFlowProject.repo;

import org.emsi.HabitFlowProject.entity.Category;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CategoryRepo extends JpaRepository<Category, Long> {

    List<Category> findAllByOwnerIsNullOrderByIdAsc();

    Optional<Category> findByIdAndOwnerIsNull(Long id);

    Optional<Category> findByIdAndOwner_Id(Long id, Long ownerId);

    boolean existsByOwnerIsNullAndNameIgnoreCase(String name);

    boolean existsByOwnerIsNullAndNameIgnoreCaseAndIdNot(String name, Long id);

    boolean existsByOwner_IdAndNameIgnoreCase(Long ownerId, String name);

    boolean existsByOwner_IdAndNameIgnoreCaseAndIdNot(Long ownerId, String name, Long id);

    @Query("""
            select c from Category c
            where c.owner is null or c.owner.id = :ownerId
            order by c.id
            """)
    List<Category> findVisible(@Param("ownerId") Long ownerId);

    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("""
            select c from Category c
            where c.id = :id and (c.owner is null or c.owner.id = :ownerId)
            """)
    Optional<Category> findVisibleForWrite(@Param("id") Long id, @Param("ownerId") Long ownerId);
}
