package org.emsi.HabitFlowProject.service.impl;

import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.emsi.HabitFlowProject.controller.dto.HabitRecordCreateRequest;
import org.emsi.HabitFlowProject.controller.dto.HabitRecordPageResponse;
import org.emsi.HabitFlowProject.controller.dto.HabitRecordResponse;
import org.emsi.HabitFlowProject.controller.dto.HabitRecordUpdateRequest;
import org.emsi.HabitFlowProject.entity.Habit;
import org.emsi.HabitFlowProject.entity.HabitRecord;
import org.emsi.HabitFlowProject.exception.HabitNotFoundException;
import org.emsi.HabitFlowProject.exception.HabitRecordNotFoundException;
import org.emsi.HabitFlowProject.exception.HabitRecordReplayConflictException;
import org.emsi.HabitFlowProject.repo.HabitRecordRepo;
import org.emsi.HabitFlowProject.repo.HabitRepo;
import org.emsi.HabitFlowProject.service.facade.HabitRecordService;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class HabitRecordServiceImpl implements HabitRecordService {
    private final HabitRepo habits;
    private final HabitRecordRepo records;

    @Override
    @Transactional(readOnly = true)
    public HabitRecordPageResponse getHistory(Long ownerId, UUID habitId, LocalDate from, LocalDate to,
                                              Pageable pageable) {
        habits.findByIdAndOwner_Id(habitId, ownerId).orElseThrow(HabitNotFoundException::new);
        if (from != null && to != null && from.isAfter(to)) {
            throw new ValidationException("La date de début de l’intervalle doit précéder ou égaler sa fin.");
        }
        if (pageable.getOffset() > Integer.MAX_VALUE) {
            throw new ValidationException("La page demandée dépasse la limite de pagination.");
        }

        Specification<HabitRecord> criteria = (record, query, builder) ->
                builder.equal(record.get("habit").get("id"), habitId);
        if (from != null) {
            criteria = criteria.and((record, query, builder) ->
                    builder.greaterThanOrEqualTo(record.get("recordDate"), from));
        }
        if (to != null) {
            criteria = criteria.and((record, query, builder) ->
                    builder.lessThanOrEqualTo(record.get("recordDate"), to));
        }
        return HabitRecordPageResponse.from(records.findAll(criteria, pageable).map(HabitRecordResponse::from));
    }

    @Override
    @Transactional
    public Registration register(Long ownerId, UUID habitId, HabitRecordCreateRequest request) {
        Habit habit = habits.findOwnedForUpdate(habitId, ownerId).orElseThrow(HabitNotFoundException::new);
        LocalDate today = HabitDates.today(request.timeZone());
        return records.findByHabit_IdAndClientKey(habitId, request.clientKey())
                .map(existing -> replay(existing, request))
                .orElseGet(() -> create(habit, request, today));
    }

    @Override
    @Transactional
    public HabitRecordResponse correct(Long ownerId, UUID recordId, HabitRecordUpdateRequest request) {
        HabitRecord record = lockOwnedRecord(ownerId, recordId);
        validateDate(record.getHabit(), request.recordDate(), HabitDates.today(request.timeZone()));
        record.correct(request.recordDate(), request.quantity().setScale(3));
        return HabitRecordResponse.from(record);
    }

    @Override
    @Transactional
    public void delete(Long ownerId, UUID recordId) {
        records.delete(lockOwnedRecord(ownerId, recordId));
    }

    private HabitRecord lockOwnedRecord(Long ownerId, UUID recordId) {
        UUID habitId = records.findOwnedHabitId(recordId, ownerId).orElseThrow(HabitRecordNotFoundException::new);
        habits.findOwnedForUpdate(habitId, ownerId).orElseThrow(HabitRecordNotFoundException::new);
        return records.findByIdAndHabit_Id(recordId, habitId).orElseThrow(HabitRecordNotFoundException::new);
    }

    private Registration create(Habit habit, HabitRecordCreateRequest request, LocalDate today) {
        validateDate(habit, request.recordDate(), today);
        HabitRecord saved = records.save(
                new HabitRecord(habit, request.recordDate(), request.quantity().setScale(3), request.clientKey()));
        return new Registration(HabitRecordResponse.from(saved), true);
    }

    private static void validateDate(Habit habit, LocalDate date, LocalDate today) {
        if (date.isBefore(habit.getStartDate()) || date.isAfter(today)) {
            throw new ValidationException(
                    "La date de réalisation doit être comprise entre le début de l’habitude et aujourd’hui.");
        }
        if (habit.getArchivedOn() != null && !date.isBefore(habit.getArchivedOn())) {
            throw new ValidationException("La date de réalisation doit précéder l’archivage de l’habitude.");
        }
    }

    private Registration replay(HabitRecord existing, HabitRecordCreateRequest request) {
        if (!existing.getRecordDate().equals(request.recordDate())
                || existing.getQuantity().compareTo(request.quantity()) != 0) {
            throw new HabitRecordReplayConflictException();
        }
        return new Registration(HabitRecordResponse.from(existing), false);
    }
}
