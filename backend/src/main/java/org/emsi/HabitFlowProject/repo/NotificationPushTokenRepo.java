package org.emsi.HabitFlowProject.repo;


import org.emsi.HabitFlowProject.entity.NotificationPushToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface NotificationPushTokenRepo extends JpaRepository<NotificationPushToken, Long> {
    List<NotificationPushToken> findByClient_Id(Long clientId);
    Optional<NotificationPushToken> findByExpoPushToken(String expoPushToken);
}