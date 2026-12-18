package org.emsi.HabitFlowProject.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.emsi.HabitFlowProject.enumeration.PushStatus;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "notification")
@Data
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

    @Column(name = "push_error", length = 500)
    private String pushError;

    private LocalDateTime sentAt;

    @Builder.Default
    private boolean read = false;

    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
    }
}