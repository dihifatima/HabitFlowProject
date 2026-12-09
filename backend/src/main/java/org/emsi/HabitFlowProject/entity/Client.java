package org.emsi.HabitFlowProject.entity;

import org.emsi.HabitFlowProject.enumeration.ClientStatus;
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

    // ---------- Gestion par l'admin ----------
    @Enumerated(EnumType.STRING)
    @Builder.Default
    private ClientStatus status = ClientStatus.ACTIVE;

    private LocalDateTime blockedAt;

    @Column(length = 255)
    private String blockReason;

    private LocalDateTime archivedAt;

    /**
     * Un client BLOCKED ou ARCHIVED est considéré comme verrouillé par Spring Security.
     * Indépendant de accountLocked (brute-force) : autoUnlockIfExpired ne peut pas le débloquer.
     */
    @Override
    public boolean isAccountNonLocked() {
        return super.isAccountNonLocked()
                && status != ClientStatus.BLOCKED
                && status != ClientStatus.ARCHIVED;
    }
}