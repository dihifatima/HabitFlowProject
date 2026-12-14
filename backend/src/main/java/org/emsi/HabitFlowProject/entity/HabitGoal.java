package org.emsi.HabitFlowProject.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "habit_goal")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class HabitGoal {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "habit_id", nullable = false, updatable = false)
    private Habit habit;

    @Column(nullable = false, precision = 12, scale = 3)
    private BigDecimal target;

    @Column(nullable = false, updatable = false)
    private LocalDate validFrom;

    private LocalDate validUntil;

    public HabitGoal(Habit habit, BigDecimal target, LocalDate validFrom, LocalDate validUntil) {
        this.habit = habit;
        this.target = target;
        this.validFrom = validFrom;
        this.validUntil = validUntil;
    }
}
