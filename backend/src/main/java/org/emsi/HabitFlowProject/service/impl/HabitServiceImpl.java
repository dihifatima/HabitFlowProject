package org.emsi.HabitFlowProject.service.impl;

import lombok.RequiredArgsConstructor;
import org.emsi.HabitFlowProject.controller.dto.HabitCreateRequest;
import org.emsi.HabitFlowProject.controller.dto.HabitPageResponse;
import org.emsi.HabitFlowProject.controller.dto.HabitResponse;
import org.emsi.HabitFlowProject.controller.dto.HabitUpdateRequest;
import org.emsi.HabitFlowProject.entity.Category;
import org.emsi.HabitFlowProject.entity.Habit;
import org.emsi.HabitFlowProject.entity.HabitGoal;
import org.emsi.HabitFlowProject.enumeration.HabitState;
import org.emsi.HabitFlowProject.exception.CategoryNotFoundException;
import org.emsi.HabitFlowProject.exception.HabitNotFoundException;
import org.emsi.HabitFlowProject.repo.CategoryRepo;
import org.emsi.HabitFlowProject.repo.ClientRepo;
import org.emsi.HabitFlowProject.repo.HabitGoalRepo;
import org.emsi.HabitFlowProject.repo.HabitRepo;
import org.emsi.HabitFlowProject.service.facade.HabitService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class HabitServiceImpl implements HabitService {
    private final HabitRepo habits;
    private final HabitGoalRepo goals;
    private final CategoryRepo categories;
    private final ClientRepo clients;

    @Override
    @Transactional(readOnly = true)
    public HabitPageResponse getAll(Long ownerId, String query, Long categoryId, HabitState state,
                                   Pageable pageable) {
        Specification<Habit> filter = (habit, criteria, builder) ->
                builder.equal(habit.get("owner").get("id"), ownerId);
        if (query != null && !query.isBlank()) {
            String pattern = "%" + escapeLike(query.strip().toLowerCase(Locale.ROOT)) + "%";
            filter = filter.and((habit, criteria, builder) ->
                    builder.like(builder.lower(habit.get("title")), pattern, '\\'));
        }
        if (categoryId != null) {
            filter = filter.and((habit, criteria, builder) ->
                    builder.equal(habit.get("category").get("id"), categoryId));
        }
        if (state == HabitState.ACTIVE) {
            filter = filter.and((habit, criteria, builder) -> builder.isNull(habit.get("archivedOn")));
        } else if (state == HabitState.ARCHIVED) {
            filter = filter.and((habit, criteria, builder) -> builder.isNotNull(habit.get("archivedOn")));
        }

        Page<Habit> page = habits.findAll(filter, pageable);
        var ids = page.getContent().stream().map(Habit::getId).toList();
        Map<UUID, HabitGoal> initialGoals = ids.isEmpty() ? Map.of() : goals.findInitialGoals(ids).stream()
                .collect(Collectors.toMap(goal -> goal.getHabit().getId(), Function.identity()));
        return HabitPageResponse.from(page.map(habit -> HabitResponse.from(habit, initialGoals.get(habit.getId()))));
    }

    @Override
    @Transactional(readOnly = true)
    public HabitResponse getById(Long ownerId, UUID id) {
        Habit habit = habits.findByIdAndOwner_Id(id, ownerId).orElseThrow(HabitNotFoundException::new);
        return withInitialGoal(habit);
    }

    @Override
    @Transactional
    public HabitResponse create(Long ownerId, HabitCreateRequest request) {
        Category category = requireVisibleCategory(ownerId, request.categoryId());
        Habit habit = habits.save(Habit.builder()
                .owner(clients.getReferenceById(ownerId))
                .category(category)
                .title(request.title().strip())
                .description(request.description())
                .frequency(request.frequency())
                .unit(request.unit().strip())
                .startDate(request.startDate())
                .build());
        HabitGoal goal = goals.saveAndFlush(new HabitGoal(habit, request.initialTarget(), habit.getStartDate(), null));
        return HabitResponse.from(habit, goal);
    }

    @Override
    @Transactional
    public HabitResponse update(Long ownerId, UUID id, HabitUpdateRequest request) {
        Habit habit = lockOwnedHabit(ownerId, id);
        Category category = requireVisibleCategory(ownerId, request.categoryId());
        habit.updateDetails(request.title().strip(), request.description(), category);
        habits.flush();
        return withInitialGoal(habit);
    }

    @Override
    @Transactional
    public void delete(Long ownerId, UUID id) {
        Habit habit = lockOwnedHabit(ownerId, id);
        goals.deleteAllByHabitId(habit.getId());
        habits.delete(habit);
    }

    private HabitResponse withInitialGoal(Habit habit) {
        return HabitResponse.from(habit, goals.findByHabit_IdAndValidFrom(habit.getId(), habit.getStartDate())
                .orElse(null));
    }

    private Habit lockOwnedHabit(Long ownerId, UUID id) {
        return habits.findOwnedForUpdate(id, ownerId).orElseThrow(HabitNotFoundException::new);
    }

    private Category requireVisibleCategory(Long ownerId, Long categoryId) {
        return categories.findVisibleForWrite(categoryId, ownerId)
                .orElseThrow(() -> new CategoryNotFoundException(categoryId));
    }

    private String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
