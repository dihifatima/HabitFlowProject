package org.emsi.HabitFlowProject.repo;

import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.enumeration.ClientStatus;
import org.emsi.HabitFlowProject.enumeration.NotificationFrequency;
import org.springframework.data.jpa.repository.JpaRepository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface ClientRepo extends JpaRepository<Client,Long> {
    // status == null -> tous les clients sauf les archivés
    @Query("""
        SELECT c FROM Client c
        WHERE ((:status IS NULL
                AND (c.status IS NULL
                     OR c.status <> org.emsi.HabitFlowProject.enumeration.ClientStatus.ARCHIVED))
               OR c.status = :status)
          AND (LOWER(c.firstname) LIKE CONCAT('%', :search, '%')
               OR LOWER(c.lastname) LIKE CONCAT('%', :search, '%')
               OR LOWER(c.email) LIKE CONCAT('%', :search, '%'))
        """)
    Page<Client> search(@Param("status") ClientStatus status,
                        @Param("search") String search,
                        Pageable pageable);

    long countByStatus(ClientStatus status);
    long countByCreatedAtGreaterThanEqual(LocalDateTime from);
    long countByCreatedAtBetween(LocalDateTime from, LocalDateTime to);

    // AJOUT (US 6.6) : clients actifs qui ont choisi un résumé (quotidien ou hebdomadaire)
    @Query("""
        SELECT c FROM Client c
        WHERE c.notificationsEnabled = true
          AND c.enabled = true
          AND c.status = :status
          AND c.notificationFrequency IN :frequencies
        """)
    List<Client> findSummaryRecipients(@Param("status") ClientStatus status,
                                       @Param("frequencies") Collection<NotificationFrequency> frequencies);
}
