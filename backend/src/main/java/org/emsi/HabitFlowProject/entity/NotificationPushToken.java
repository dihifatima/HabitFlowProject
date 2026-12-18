package org.emsi.HabitFlowProject.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "NotificationPushToken")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationPushToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "client_id", nullable = false)
    private Client client;

    @Column(nullable = false, length = 512)
    private String expoPushToken;

    private LocalDateTime registeredAt;
    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        return other instanceof NotificationPushToken entity && getId() != null && getId().equals(entity.getId());
    }

    @Override
    public int hashCode() {
        return NotificationPushToken.class.hashCode();
    }
}
