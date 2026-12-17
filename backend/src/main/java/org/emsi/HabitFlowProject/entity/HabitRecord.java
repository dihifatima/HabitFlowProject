package org.emsi.HabitFlowProject.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "habit_record")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class HabitRecord {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "habit_id", nullable = false, updatable = false)
    private Habit habit;

    @Column(nullable = false)
    private LocalDate recordDate;

    @Column(nullable = false, precision = 12, scale = 3)
    private BigDecimal quantity;

    @Column(nullable = false, updatable = false)
    private UUID clientKey;

    public HabitRecord(Habit habit, LocalDate recordDate, BigDecimal quantity, UUID clientKey) {
        this.habit = habit;
        this.recordDate = recordDate;
        this.quantity = quantity;
        this.clientKey = clientKey;
    }

    public void correct(LocalDate recordDate, BigDecimal quantity) {
        this.recordDate = recordDate;
        this.quantity = quantity;
    }
}
