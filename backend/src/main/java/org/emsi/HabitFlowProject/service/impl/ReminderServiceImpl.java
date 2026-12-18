package org.emsi.HabitFlowProject.service.impl;

import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.emsi.HabitFlowProject.controller.dto.ReminderRequest;
import org.emsi.HabitFlowProject.controller.dto.ReminderResponse;
import org.emsi.HabitFlowProject.entity.Habit;
import org.emsi.HabitFlowProject.entity.Reminder;
import org.emsi.HabitFlowProject.enumeration.HabitState;
import org.emsi.HabitFlowProject.exception.HabitNotFoundException;
import org.emsi.HabitFlowProject.exception.ReminderConflictException;
import org.emsi.HabitFlowProject.exception.ReminderNotFoundException;
import org.emsi.HabitFlowProject.repo.HabitRepo;
import org.emsi.HabitFlowProject.repo.ReminderRepo;
import org.emsi.HabitFlowProject.service.facade.ReminderService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ReminderServiceImpl implements ReminderService {
    private static final int MAX_REMINDERS_PER_HABIT = 5;

    private final ReminderRepo reminders;
    private final HabitRepo habits;

    @Override
    @Transactional(readOnly = true)
    public List<ReminderResponse> getAll(Long ownerId, UUID habitId) {
        findHabit(ownerId, habitId);
        return reminders.findByHabit_IdOrderByReminderTimeAsc(habitId).stream()
                .map(ReminderResponse::from).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ReminderResponse getById(Long ownerId, UUID habitId, UUID reminderId) {
        findHabit(ownerId, habitId);
        return ReminderResponse.from(findReminder(habitId, reminderId));
    }

    @Override
    @Transactional
    public ReminderResponse create(Long ownerId, UUID habitId, ReminderRequest request) {
        Habit habit = lockHabit(ownerId, habitId);
        requireActive(habit);

        LocalTime time = request.reminderTime().truncatedTo(ChronoUnit.MINUTES);
        Set<DayOfWeek> days = new HashSet<>(request.daysOfWeek());
        String zone = validZone(request.timeZone());

        List<Reminder> existing = reminders.findByHabit_IdOrderByReminderTimeAsc(habitId);
        if (existing.size() >= MAX_REMINDERS_PER_HABIT) {
            throw new ReminderConflictException(
                    "Une habitude ne peut pas avoir plus de " + MAX_REMINDERS_PER_HABIT + " rappels.");
        }
        requireNoDuplicate(existing, null, time, days);

        Reminder saved = reminders.saveAndFlush(Reminder.builder()
                .habit(habit)
                .reminderTime(time)
                .timeZone(zone)
                .daysOfWeek(days)
                .enabled(request.enabled() == null || request.enabled())
                .build());
        return ReminderResponse.from(saved);
    }

    @Override
    @Transactional
    public ReminderResponse update(Long ownerId, UUID habitId, UUID reminderId, ReminderRequest request) {
        Habit habit = lockHabit(ownerId, habitId);
        requireActive(habit);
        Reminder reminder = findReminder(habitId, reminderId);

        LocalTime time = request.reminderTime().truncatedTo(ChronoUnit.MINUTES);
        Set<DayOfWeek> days = new HashSet<>(request.daysOfWeek());
        String zone = validZone(request.timeZone());

        requireNoDuplicate(reminders.findByHabit_IdOrderByReminderTimeAsc(habitId), reminderId, time, days);

        reminder.update(time, zone, days,
                request.enabled() == null ? reminder.isEnabled() : request.enabled());
        return ReminderResponse.from(reminders.saveAndFlush(reminder));
    }

    @Override
    @Transactional
    public ReminderResponse setEnabled(Long ownerId, UUID habitId, UUID reminderId, boolean enabled) {
        Habit habit = lockHabit(ownerId, habitId);
        if (enabled) {
            requireActive(habit);
        }
        Reminder reminder = findReminder(habitId, reminderId);
        reminder.changeEnabled(enabled);
        return ReminderResponse.from(reminders.saveAndFlush(reminder));
    }

    @Override
    @Transactional
    public void delete(Long ownerId, UUID habitId, UUID reminderId) {
        findHabit(ownerId, habitId);
        reminders.delete(findReminder(habitId, reminderId));
    }

    // ---------- utilitaires ----------

    private Habit findHabit(Long ownerId, UUID habitId) {
        return habits.findByIdAndOwner_Id(habitId, ownerId).orElseThrow(HabitNotFoundException::new);
    }

    private Habit lockHabit(Long ownerId, UUID habitId) {
        return habits.findOwnedForUpdate(habitId, ownerId).orElseThrow(HabitNotFoundException::new);
    }

    private Reminder findReminder(UUID habitId, UUID reminderId) {
        return reminders.findByIdAndHabit_Id(reminderId, habitId).orElseThrow(ReminderNotFoundException::new);
    }

    private void requireActive(Habit habit) {
        if (habit.getState() == HabitState.ARCHIVED) {
            throw new ReminderConflictException("Impossible de configurer un rappel sur une habitude archivée.");
        }
    }

    private void requireNoDuplicate(List<Reminder> existing, UUID excludedId, LocalTime time, Set<DayOfWeek> days) {
        boolean duplicate = existing.stream().anyMatch(r ->
                !r.getId().equals(excludedId)
                        && r.getReminderTime().equals(time)
                        && r.getDaysOfWeek().equals(days));
        if (duplicate) {
            throw new ReminderConflictException("Un rappel identique existe déjà pour cette habitude.");
        }
    }

    private String validZone(String value) {
        try {
            return ZoneId.of(value.strip()).getId();
        } catch (DateTimeException e) {
            throw new ValidationException("Le fuseau horaire est invalide.");
        }
    }
}