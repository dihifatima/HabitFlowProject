package org.emsi.HabitFlowProject.repo;

import org.emsi.HabitFlowProject.entity.Notification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface NotificationRepo  extends JpaRepository<Notification,Long> {
    List<Notification> findByClient_IdOrderByCreatedAtDesc(Long clientId);

    List<Notification> findByClient_IdAndReadFalseOrderByCreatedAtDesc(Long clientId);

    // ---------- AJOUTS (US 6.3) ----------

    // Pagination (le tri est fourni par le Pageable)
    Page<Notification> findByClient_Id(Long clientId, Pageable pageable);

    // Compteur pour le badge
    long countByClient_IdAndReadFalse(Long clientId);

    // Accès filtré par propriétaire : renvoie vide si la notification n'appartient pas au client
    Optional<Notification> findByIdAndClient_Id(Long id, Long clientId);

    @Modifying
    @Query("update Notification n set n.read = true where n.client.id = :clientId and n.read = false")
    int markAllAsRead(@Param("clientId") Long clientId);

    // ---------- AJOUT (US 6.6) ----------
    // Nombre de rappels reçus depuis une date : contenu des résumés (les résumés eux-mêmes
    // n'ont pas de reminderId, ils ne sont donc jamais comptés).
    long countByClient_IdAndReminderIdIsNotNullAndCreatedAtAfter(Long clientId, LocalDateTime since);
}
