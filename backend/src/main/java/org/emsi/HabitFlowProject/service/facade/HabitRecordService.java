package org.emsi.HabitFlowProject.service.facade;

import org.emsi.HabitFlowProject.controller.dto.HabitRecordCreateRequest;
import org.emsi.HabitFlowProject.controller.dto.HabitRecordPageResponse;
import org.emsi.HabitFlowProject.controller.dto.HabitRecordResponse;
import org.emsi.HabitFlowProject.controller.dto.HabitRecordUpdateRequest;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.UUID;

public interface HabitRecordService {
    HabitRecordPageResponse getHistory(Long ownerId, UUID habitId, LocalDate from, LocalDate to, Pageable pageable);

    Registration register(Long ownerId, UUID habitId, HabitRecordCreateRequest request);

    HabitRecordResponse correct(Long ownerId, UUID recordId, HabitRecordUpdateRequest request);

    void delete(Long ownerId, UUID recordId);

    record Registration(HabitRecordResponse record, boolean created) {}
}
