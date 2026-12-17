package org.emsi.HabitFlowProject.repo;

import org.emsi.HabitFlowProject.entity.Notification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface NotificationRepo  extends JpaRepository<Notification,Long> {
    List<Notification> findByClient_IdOrderByCreatedAtDesc(Long clientId);

    List<Notification> findByClient_IdAndReadFalseOrderByCreatedAtDesc(Long clientId);

}
