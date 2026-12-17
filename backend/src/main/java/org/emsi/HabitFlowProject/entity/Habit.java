package org.emsi.HabitFlowProject.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.emsi.HabitFlowProject.enumeration.HabitFrequency;
import org.emsi.HabitFlowProject.enumeration.HabitState;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Entity
@Table(name = "habit")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Habit {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false, updatable = false)
    private Client owner;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @Column(nullable = false, length = 90)
    private String title;

    @Column(length = 400)
    private String description;

    @Column(nullable = false, length = 16, updatable = false)
    private String unit;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 6, updatable = false)
    private HabitFrequency frequency;

    @Column(nullable = false, updatable = false)
    private LocalDate startDate;

    private LocalDate archivedOn;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private LocalDateTime updatedAt;

    @Builder
    public Habit(Client owner, Category category, String title, String description,
                 String unit, HabitFrequency frequency, LocalDate startDate) {
        this.owner = owner;
        this.category = category;
        this.title = title;
        this.description = description;
        this.unit = unit;
        this.frequency = frequency;
        this.startDate = startDate;
    }

    public void updateDetails(String title, String description, Category category) {
        this.title = title;
        this.description = description;
        this.category = category;
    }

    public HabitState getState() {
        return archivedOn == null ? HabitState.ACTIVE : HabitState.ARCHIVED;
    }

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now(ZoneId.systemDefault()).truncatedTo(ChronoUnit.MICROS);
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now(ZoneId.systemDefault()).truncatedTo(ChronoUnit.MICROS);
    }
}
