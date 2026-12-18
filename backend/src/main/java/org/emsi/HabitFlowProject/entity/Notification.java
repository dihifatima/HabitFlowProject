package org.emsi.HabitFlowProject.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import org.emsi.HabitFlowProject.enumeration.PushStatus;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;

@Entity
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "client_id", nullable = false)
    private Client client;

    @Column(length = 120)
    private String title;

    @Column(length = 500)
    private String body;

    private UUID reminderId;

    private UUID habitId;

    @Enumerated(EnumType.STRING)
    @Builder.Default
    @Column(name = "push_status", nullable = false, length = 32)
    private PushStatus pushStatus = PushStatus.PENDING;

    @Column(length = 500)
    private String pushError;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now(ZoneId.systemDefault());
        }
   }

    private LocalDateTime sentAt;

    @Builder.Default
    private boolean read = false;

    private LocalDateTime createdAt;

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        return other instanceof Notification entity && getId() != null && getId().equals(entity.getId());
    }

    @Override
    public int hashCode() {
        return Notification.class.hashCode();
    }
}
