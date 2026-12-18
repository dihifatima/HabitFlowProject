package org.emsi.HabitFlowProject.controller.dto;

import org.emsi.HabitFlowProject.entity.HabitRecord;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record HabitRecordResponse(UUID id, UUID habitId, LocalDate recordDate, BigDecimal quantity, UUID clientKey) {
    public static HabitRecordResponse from(HabitRecord record) {
        return new HabitRecordResponse(record.getId(), record.getHabit().getId(),
                record.getRecordDate(), record.getQuantity(), record.getClientKey());
    }
}
