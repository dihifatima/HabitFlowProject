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

    private UUID replacedGoalId;

    private LocalDate replacedGoalValidUntil;

    public HabitGoal(Habit habit, BigDecimal target, LocalDate validFrom, LocalDate validUntil) {
        this.habit = habit;
        this.target = target;
        this.validFrom = validFrom;
        this.validUntil = validUntil;
    }

    public void closeAt(LocalDate date) {
        if (!date.isAfter(validFrom) || (validUntil != null && date.isAfter(validUntil))) {
            throw new IllegalArgumentException("La clôture doit respecter la période de la cible.");
        }
        validUntil = date;
    }

    public void updateTarget(BigDecimal target) {
        this.target = target;
    }

    public void replaceAtStart(HabitGoal previous) {
        replacedGoalId = previous.id;
        replacedGoalValidUntil = previous.validUntil;
        previous.closeAt(validFrom);
    }

    public void restorePreviousEnd(HabitGoal previous) {
        if (!validFrom.equals(previous.validUntil)) {
            throw new IllegalStateException("La période de la cible remplacée a changé.");
        }
        previous.validUntil = replacedGoalValidUntil;
    }

    public void forgetReplacement() {
        replacedGoalId = null;
        replacedGoalValidUntil = null;
    }
}
