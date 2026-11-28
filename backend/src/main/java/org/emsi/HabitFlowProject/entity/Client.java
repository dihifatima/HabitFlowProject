package org.emsi.HabitFlowProject.entity;


import org.emsi.HabitFlowProject.enumeration.NotificationFrequency;
import org.emsi.HabitFlowProject.user.User;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;

import java.time.LocalDateTime;

@Entity
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Table(name = "client")
public class Client extends User {

    private String profilePicture;

    @Builder.Default
    private boolean notificationsEnabled = false;

    @Enumerated(EnumType.STRING)
    @Builder.Default
    private NotificationFrequency notificationFrequency = NotificationFrequency.REALTIME;

    private LocalDateTime lastActiveAt;

    @Builder.Default
    private boolean onboardingCompleted = false;


}