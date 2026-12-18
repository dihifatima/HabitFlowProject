package org.emsi.HabitFlowProject.repo;

import org.emsi.HabitFlowProject.entity.Reminder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReminderRepo extends JpaRepository<Reminder, UUID> {
    List<Reminder> findByHabit_IdOrderByReminderTimeAsc(UUID habitId);

    Optional<Reminder> findByIdAndHabit_Id(UUID id, UUID habitId);

    // MODIFIÉ (US 6.6) : la condition "c.notificationsEnabled = true" est retirée.
    // Un client qui désactive les notifications garde ses rappels dans la boîte de réception ;
    // seule la push est coupée (décidé au moment de l'envoi, cf. NotificationDispatchService).
    @Query("""
            select r from Reminder r
            join fetch r.habit h
            join fetch h.owner c
            where r.enabled = true
              and h.archivedOn is null
              and c.enabled = true
              and c.status = org.emsi.HabitFlowProject.enumeration.ClientStatus.ACTIVE
            """)
    List<Reminder> findAllActiveForScheduling();

    // AJOUT (US 6.6) : un fuseau par client (celui de ses rappels), pour fixer l'heure des résumés.
    // min() rend le choix déterministe si le client a plusieurs fuseaux.
    @Query("select r.habit.owner.id, min(r.timeZone) from Reminder r group by r.habit.owner.id")
    List<Object[]> findOwnerTimeZones();
}
