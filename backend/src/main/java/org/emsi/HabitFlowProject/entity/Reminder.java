package org.emsi.HabitFlowProject.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "reminder")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Reminder {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "habit_id", nullable = false, updatable = false)
    private Habit habit;

    @Column(name = "reminder_time", nullable = false)
    private LocalTime reminderTime;

    @Column(name = "time_zone", nullable = false, length = 64)
    private String timeZone;

    @Column(nullable = false)
    private boolean enabled;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "reminder_day", joinColumns = @JoinColumn(name = "reminder_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "day_of_week", nullable = false, length = 9)
    private Set<DayOfWeek> daysOfWeek = new HashSet<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Builder
    public Reminder(Habit habit, LocalTime reminderTime, String timeZone,
                    boolean enabled, Set<DayOfWeek> daysOfWeek) {
        this.habit = habit;
        this.reminderTime = reminderTime;
        this.timeZone = timeZone;
        this.enabled = enabled;
        this.daysOfWeek = new HashSet<>(daysOfWeek);
    }

    public void update(LocalTime reminderTime, String timeZone, Set<DayOfWeek> days, boolean enabled) {
        this.reminderTime = reminderTime;
        this.timeZone = timeZone;
        this.enabled = enabled;
        this.daysOfWeek.clear();
        this.daysOfWeek.addAll(days);
        touch();
    }

    public void changeEnabled(boolean enabled) {
        this.enabled = enabled;
        touch();
    }

    private void touch() {
        this.updatedAt = LocalDateTime.now().truncatedTo(ChronoUnit.MICROS);
    }

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now().truncatedTo(ChronoUnit.MICROS);
        updatedAt = createdAt;
    }
}