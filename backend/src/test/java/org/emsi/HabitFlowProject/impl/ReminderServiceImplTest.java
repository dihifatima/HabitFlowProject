package org.emsi.HabitFlowProject.impl;

import jakarta.validation.ValidationException;
import org.emsi.HabitFlowProject.controller.dto.ReminderRequest;
import org.emsi.HabitFlowProject.controller.dto.ReminderResponse;
import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.entity.Habit;
import org.emsi.HabitFlowProject.entity.Reminder;
import org.emsi.HabitFlowProject.exception.HabitNotFoundException;
import org.emsi.HabitFlowProject.exception.ReminderConflictException;
import org.emsi.HabitFlowProject.exception.ReminderNotFoundException;
import org.emsi.HabitFlowProject.repo.HabitRepo;
import org.emsi.HabitFlowProject.repo.ReminderRepo;
import org.emsi.HabitFlowProject.service.impl.ReminderServiceImpl;
import org.emsi.HabitFlowProject.testutil.TestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReminderServiceImplTest {

    private static final Long OWNER_ID = 1L;

    @Mock
    private ReminderRepo reminders;
    @Mock
    private HabitRepo habits;

    private ReminderServiceImpl service;
    private Habit habit;
    private UUID habitId;

    @BeforeEach
    void setUp() {
        service = new ReminderServiceImpl(reminders, habits);
        Client owner = TestData.client(OWNER_ID, "fatima@emsi.ma");
        habit = Habit.builder().title("Lire").owner(owner).startDate(LocalDate.of(2026, 1, 1)).build();
        habitId = UUID.randomUUID();
        ReflectionTestUtils.setField(habit, "id", habitId);
    }

    // ---------- helpers ----------

    private Reminder reminder(LocalTime time, Set<DayOfWeek> days, boolean enabled) {
        Reminder r = Reminder.builder()
                .habit(habit).reminderTime(time).timeZone("UTC").daysOfWeek(days).enabled(enabled).build();
        ReflectionTestUtils.setField(r, "id", UUID.randomUUID());
        return r;
    }

    private ReminderRequest request(LocalTime time, Set<DayOfWeek> days, String zone, Boolean enabled) {
        return new ReminderRequest(time, days, zone, enabled);
    }

    private void archiveHabit() {
        ReflectionTestUtils.setField(habit, "archivedOn", LocalDate.of(2026, 6, 1));
    }

    private void stubFindHabit() {
        when(habits.findByIdAndOwner_Id(habitId, OWNER_ID)).thenReturn(Optional.of(habit));
    }

    private void stubLockHabit() {
        when(habits.findOwnedForUpdate(habitId, OWNER_ID)).thenReturn(Optional.of(habit));
    }

    // ---------- getAll / getById ----------

    @Test
    void getAll_returnsRemindersOfHabit() {
        stubFindHabit();
        Reminder r = reminder(LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY), true);
        when(reminders.findByHabit_IdOrderByReminderTimeAsc(habitId)).thenReturn(List.of(r));

        List<ReminderResponse> result = service.getAll(OWNER_ID, habitId);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).id()).isEqualTo(r.getId());
        assertThat(result.get(0).habitId()).isEqualTo(habitId);
        assertThat(result.get(0).reminderTime()).isEqualTo(LocalTime.of(8, 0));
    }

    @Test
    void getAll_habitNotOwned_throwsHabitNotFound() {
        when(habits.findByIdAndOwner_Id(habitId, OWNER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getAll(OWNER_ID, habitId)).isInstanceOf(HabitNotFoundException.class);
    }

    @Test
    void getById_returnsReminder() {
        stubFindHabit();
        Reminder r = reminder(LocalTime.of(9, 30), Set.of(DayOfWeek.FRIDAY), true);
        when(reminders.findByIdAndHabit_Id(r.getId(), habitId)).thenReturn(Optional.of(r));

        ReminderResponse result = service.getById(OWNER_ID, habitId, r.getId());

        assertThat(result.id()).isEqualTo(r.getId());
        assertThat(result.daysOfWeek()).containsExactly(DayOfWeek.FRIDAY);
    }

    @Test
    void getById_unknownReminder_throwsReminderNotFound() {
        stubFindHabit();
        UUID unknown = UUID.randomUUID();
        when(reminders.findByIdAndHabit_Id(unknown, habitId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getById(OWNER_ID, habitId, unknown))
                .isInstanceOf(ReminderNotFoundException.class);
    }

    // ---------- create ----------

    @Test
    void create_normalizesTimeAndZone_andEnablesByDefault() {
        stubLockHabit();
        when(reminders.findByHabit_IdOrderByReminderTimeAsc(habitId)).thenReturn(List.of());
        when(reminders.saveAndFlush(any(Reminder.class))).thenAnswer(inv -> inv.getArgument(0));

        ReminderResponse result = service.create(OWNER_ID, habitId,
                request(LocalTime.of(8, 30, 45), Set.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY),
                        " Africa/Casablanca ", null));

        ArgumentCaptor<Reminder> captor = ArgumentCaptor.forClass(Reminder.class);
        verify(reminders).saveAndFlush(captor.capture());
        Reminder saved = captor.getValue();
        assertThat(saved.getHabit()).isSameAs(habit);
        assertThat(saved.getReminderTime()).isEqualTo(LocalTime.of(8, 30));   // secondes tronquées
        assertThat(saved.getTimeZone()).isEqualTo("Africa/Casablanca");        // espaces retirés
        assertThat(saved.getDaysOfWeek()).containsExactlyInAnyOrder(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY);
        assertThat(saved.isEnabled()).isTrue();
        assertThat(result.enabled()).isTrue();
    }

    @Test
    void create_explicitlyDisabled_isSavedDisabled() {
        stubLockHabit();
        when(reminders.findByHabit_IdOrderByReminderTimeAsc(habitId)).thenReturn(List.of());
        when(reminders.saveAndFlush(any(Reminder.class))).thenAnswer(inv -> inv.getArgument(0));

        ReminderResponse result = service.create(OWNER_ID, habitId,
                request(LocalTime.of(7, 0), Set.of(DayOfWeek.SUNDAY), "UTC", false));

        assertThat(result.enabled()).isFalse();
    }

    @Test
    void create_habitNotFound_throwsHabitNotFound() {
        when(habits.findOwnedForUpdate(habitId, OWNER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(OWNER_ID, habitId,
                request(LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY), "UTC", null)))
                .isInstanceOf(HabitNotFoundException.class);

        verify(reminders, never()).saveAndFlush(any());
    }

    @Test
    void create_archivedHabit_throwsConflict() {
        archiveHabit();
        stubLockHabit();

        assertThatThrownBy(() -> service.create(OWNER_ID, habitId,
                request(LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY), "UTC", null)))
                .isInstanceOf(ReminderConflictException.class)
                .hasMessageContaining("archivée");

        verify(reminders, never()).saveAndFlush(any());
    }

    @Test
    void create_invalidTimeZone_throwsValidationException() {
        stubLockHabit();

        assertThatThrownBy(() -> service.create(OWNER_ID, habitId,
                request(LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY), "Mars/Olympus", null)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("fuseau");

        verify(reminders, never()).saveAndFlush(any());
    }

    @Test
    void create_maxRemindersReached_throwsConflict() {
        stubLockHabit();
        List<Reminder> five = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            five.add(reminder(LocalTime.of(6 + i, 0), Set.of(DayOfWeek.MONDAY), true));
        }
        when(reminders.findByHabit_IdOrderByReminderTimeAsc(habitId)).thenReturn(five);

        assertThatThrownBy(() -> service.create(OWNER_ID, habitId,
                request(LocalTime.of(20, 0), Set.of(DayOfWeek.TUESDAY), "UTC", null)))
                .isInstanceOf(ReminderConflictException.class)
                .hasMessageContaining("5");

        verify(reminders, never()).saveAndFlush(any());
    }

    @Test
    void create_duplicateTimeAndDays_throwsConflict() {
        stubLockHabit();
        Reminder existing = reminder(LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY), true);
        when(reminders.findByHabit_IdOrderByReminderTimeAsc(habitId)).thenReturn(List.of(existing));

        assertThatThrownBy(() -> service.create(OWNER_ID, habitId,
                request(LocalTime.of(8, 0, 30), Set.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY), "UTC", null)))
                .isInstanceOf(ReminderConflictException.class)
                .hasMessageContaining("identique");

        verify(reminders, never()).saveAndFlush(any());
    }

    @Test
    void create_sameTimeButDifferentDays_isAllowed() {
        stubLockHabit();
        Reminder existing = reminder(LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY), true);
        when(reminders.findByHabit_IdOrderByReminderTimeAsc(habitId)).thenReturn(List.of(existing));
        when(reminders.saveAndFlush(any(Reminder.class))).thenAnswer(inv -> inv.getArgument(0));

        ReminderResponse result = service.create(OWNER_ID, habitId,
                request(LocalTime.of(8, 0), Set.of(DayOfWeek.FRIDAY), "UTC", null));

        assertThat(result.daysOfWeek()).containsExactly(DayOfWeek.FRIDAY);
    }

    // ---------- update ----------

    @Test
    void update_changesFields_andKeepsEnabledWhenNull() {
        stubLockHabit();
        Reminder existing = reminder(LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY), true);
        when(reminders.findByIdAndHabit_Id(existing.getId(), habitId)).thenReturn(Optional.of(existing));
        when(reminders.findByHabit_IdOrderByReminderTimeAsc(habitId)).thenReturn(List.of(existing));
        when(reminders.saveAndFlush(existing)).thenReturn(existing);

        ReminderResponse result = service.update(OWNER_ID, habitId, existing.getId(),
                request(LocalTime.of(21, 15, 59), Set.of(DayOfWeek.SATURDAY), "Europe/Paris", null));

        assertThat(existing.getReminderTime()).isEqualTo(LocalTime.of(21, 15));
        assertThat(existing.getTimeZone()).isEqualTo("Europe/Paris");
        assertThat(existing.getDaysOfWeek()).containsExactly(DayOfWeek.SATURDAY);
        assertThat(existing.isEnabled()).isTrue();   // enabled == null : valeur conservée
        assertThat(result.reminderTime()).isEqualTo(LocalTime.of(21, 15));
    }

    @Test
    void update_canDisableExplicitly() {
        stubLockHabit();
        Reminder existing = reminder(LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY), true);
        when(reminders.findByIdAndHabit_Id(existing.getId(), habitId)).thenReturn(Optional.of(existing));
        when(reminders.findByHabit_IdOrderByReminderTimeAsc(habitId)).thenReturn(List.of(existing));
        when(reminders.saveAndFlush(existing)).thenReturn(existing);

        service.update(OWNER_ID, habitId, existing.getId(),
                request(LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY), "UTC", false));

        assertThat(existing.isEnabled()).isFalse();
    }

    @Test
    void update_conflictsWithAnotherReminder_throwsConflict() {
        stubLockHabit();
        Reminder target = reminder(LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY), true);
        Reminder other = reminder(LocalTime.of(18, 0), Set.of(DayOfWeek.FRIDAY), true);
        when(reminders.findByIdAndHabit_Id(target.getId(), habitId)).thenReturn(Optional.of(target));
        when(reminders.findByHabit_IdOrderByReminderTimeAsc(habitId)).thenReturn(List.of(target, other));

        assertThatThrownBy(() -> service.update(OWNER_ID, habitId, target.getId(),
                request(LocalTime.of(18, 0), Set.of(DayOfWeek.FRIDAY), "UTC", null)))
                .isInstanceOf(ReminderConflictException.class);

        verify(reminders, never()).saveAndFlush(any());
    }

    @Test
    void update_archivedHabit_throwsConflict() {
        archiveHabit();
        stubLockHabit();

        assertThatThrownBy(() -> service.update(OWNER_ID, habitId, UUID.randomUUID(),
                request(LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY), "UTC", null)))
                .isInstanceOf(ReminderConflictException.class);
    }

    @Test
    void update_unknownReminder_throwsReminderNotFound() {
        stubLockHabit();
        UUID unknown = UUID.randomUUID();
        when(reminders.findByIdAndHabit_Id(unknown, habitId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(OWNER_ID, habitId, unknown,
                request(LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY), "UTC", null)))
                .isInstanceOf(ReminderNotFoundException.class);
    }

    @Test
    void update_invalidTimeZone_throwsValidationException() {
        stubLockHabit();
        Reminder existing = reminder(LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY), true);
        when(reminders.findByIdAndHabit_Id(existing.getId(), habitId)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.update(OWNER_ID, habitId, existing.getId(),
                request(LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY), "nope", null)))
                .isInstanceOf(ValidationException.class);

        verify(reminders, never()).saveAndFlush(any());
    }

    // ---------- setEnabled ----------

    @Test
    void setEnabled_enable_updatesReminder() {
        stubLockHabit();
        Reminder existing = reminder(LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY), false);
        when(reminders.findByIdAndHabit_Id(existing.getId(), habitId)).thenReturn(Optional.of(existing));
        when(reminders.saveAndFlush(existing)).thenReturn(existing);

        ReminderResponse result = service.setEnabled(OWNER_ID, habitId, existing.getId(), true);

        assertThat(existing.isEnabled()).isTrue();
        assertThat(result.enabled()).isTrue();
    }

    @Test
    void setEnabled_enableOnArchivedHabit_throwsConflict() {
        archiveHabit();
        stubLockHabit();

        assertThatThrownBy(() -> service.setEnabled(OWNER_ID, habitId, UUID.randomUUID(), true))
                .isInstanceOf(ReminderConflictException.class);

        verify(reminders, never()).saveAndFlush(any());
    }

    @Test
    void setEnabled_disableOnArchivedHabit_isAllowed() {
        archiveHabit();
        stubLockHabit();
        Reminder existing = reminder(LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY), true);
        when(reminders.findByIdAndHabit_Id(existing.getId(), habitId)).thenReturn(Optional.of(existing));
        when(reminders.saveAndFlush(existing)).thenReturn(existing);

        ReminderResponse result = service.setEnabled(OWNER_ID, habitId, existing.getId(), false);

        assertThat(result.enabled()).isFalse();
    }

    @Test
    void setEnabled_unknownReminder_throwsReminderNotFound() {
        stubLockHabit();
        UUID unknown = UUID.randomUUID();
        when(reminders.findByIdAndHabit_Id(unknown, habitId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.setEnabled(OWNER_ID, habitId, unknown, false))
                .isInstanceOf(ReminderNotFoundException.class);
    }

    // ---------- delete ----------

    @Test
    void delete_removesReminder() {
        stubFindHabit();
        Reminder existing = reminder(LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY), true);
        when(reminders.findByIdAndHabit_Id(existing.getId(), habitId)).thenReturn(Optional.of(existing));

        service.delete(OWNER_ID, habitId, existing.getId());

        verify(reminders).delete(existing);
    }

    @Test
    void delete_habitNotOwned_throwsHabitNotFound() {
        when(habits.findByIdAndOwner_Id(habitId, OWNER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(OWNER_ID, habitId, UUID.randomUUID()))
                .isInstanceOf(HabitNotFoundException.class);

        verify(reminders, never()).delete(any());
    }

    @Test
    void delete_unknownReminder_throwsReminderNotFound() {
        stubFindHabit();
        UUID unknown = UUID.randomUUID();
        when(reminders.findByIdAndHabit_Id(unknown, habitId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(OWNER_ID, habitId, unknown))
                .isInstanceOf(ReminderNotFoundException.class);

        verify(reminders, never()).delete(any());
    }
}
