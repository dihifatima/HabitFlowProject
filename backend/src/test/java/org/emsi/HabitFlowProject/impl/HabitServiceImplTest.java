package org.emsi.HabitFlowProject.impl;

import org.emsi.HabitFlowProject.controller.dto.HabitCreateRequest;
import org.emsi.HabitFlowProject.controller.dto.HabitUpdateRequest;
import org.emsi.HabitFlowProject.entity.Category;
import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.entity.Habit;
import org.emsi.HabitFlowProject.entity.HabitGoal;
import org.emsi.HabitFlowProject.enumeration.HabitFrequency;
import org.emsi.HabitFlowProject.exception.CategoryNotFoundException;
import org.emsi.HabitFlowProject.exception.HabitNotFoundException;
import org.emsi.HabitFlowProject.repo.CategoryRepo;
import org.emsi.HabitFlowProject.repo.ClientRepo;
import org.emsi.HabitFlowProject.repo.HabitGoalRepo;
import org.emsi.HabitFlowProject.repo.HabitRepo;
import org.emsi.HabitFlowProject.service.impl.HabitServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HabitServiceImplTest {
    private static final Long CLIENT = 17L;
    private static final Long CATEGORY = 21L;
    private static final LocalDate START = LocalDate.of(2026, 12, 9);

    @Mock private HabitRepo habits;
    @Mock private HabitGoalRepo goals;
    @Mock private CategoryRepo categories;
    @Mock private ClientRepo clients;

    @InjectMocks private HabitServiceImpl service;

    @Test
    void initializesAFullWeeklyTargetOnTheActualStartDate() {
        Client owner = Client.builder().id(CLIENT).build();
        Category category = Category.builder().id(CATEGORY).name("Lecture").build();
        when(categories.findVisibleForWrite(CATEGORY, CLIENT)).thenReturn(Optional.of(category));
        when(clients.getReferenceById(CLIENT)).thenReturn(owner);
        when(habits.save(any(Habit.class))).thenAnswer(call -> call.getArgument(0));
        when(goals.saveAndFlush(any(HabitGoal.class))).thenAnswer(call -> {
            HabitGoal goal = call.getArgument(0);
            assertThat(goal.getHabit().getOwner()).isSameAs(owner);
            assertThat(goal.getHabit().getCategory()).isSameAs(category);
            assertThat(goal.getValidFrom()).isEqualTo(START);
            assertThat(goal.getValidUntil()).isNull();
            return goal;
        });

        var saved = service.create(CLIENT, request());
        assertThat(saved.title()).isEqualTo("Lire");
        assertThat(saved.unit()).isEqualTo("pages");
        assertThat(saved.initialGoal().target()).isEqualByComparingTo("25");
        var writes = inOrder(habits, goals);
        writes.verify(habits).save(any(Habit.class));
        writes.verify(goals).saveAndFlush(any(HabitGoal.class));
    }

    @Test
    void unavailableCategoryPreventsAllWrites() {
        when(categories.findVisibleForWrite(CATEGORY, CLIENT)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(CLIENT, request())).isInstanceOf(CategoryNotFoundException.class);
        verifyNoInteractions(habits, goals, clients);
    }

    @Test
    void inaccessibleHabitPreventsWritesToItsTargetsOrCategory() {
        var id = UUID.randomUUID();
        when(habits.findOwnedForUpdate(id, CLIENT)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(CLIENT, id, new HabitUpdateRequest("Lire", null, CATEGORY)))
                .isInstanceOf(HabitNotFoundException.class);
        assertThatThrownBy(() -> service.delete(CLIENT, id)).isInstanceOf(HabitNotFoundException.class);
        verifyNoInteractions(goals, categories);
    }

    private HabitCreateRequest request() {
        return new HabitCreateRequest(" Lire ", null, CATEGORY, " pages ", HabitFrequency.WEEKLY,
                START, new BigDecimal("25"));
    }
}
