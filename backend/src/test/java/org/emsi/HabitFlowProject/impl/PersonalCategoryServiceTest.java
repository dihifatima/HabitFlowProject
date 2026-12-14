package org.emsi.HabitFlowProject.impl;

import org.emsi.HabitFlowProject.controller.dto.CategoryRequest;
import org.emsi.HabitFlowProject.controller.dto.VisibleCategoryResponse;
import org.emsi.HabitFlowProject.entity.Category;
import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.exception.CategoryAlreadyExistsException;
import org.emsi.HabitFlowProject.exception.CategoryInUseException;
import org.emsi.HabitFlowProject.exception.CategoryNotFoundException;
import org.emsi.HabitFlowProject.repo.CategoryRepo;
import org.emsi.HabitFlowProject.repo.ClientRepo;
import org.emsi.HabitFlowProject.repo.HabitRepo;
import org.emsi.HabitFlowProject.service.impl.CategoryServiceImpl;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.sql.SQLException;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PersonalCategoryServiceTest {
    private static final Long CLIENT = 17L;
    private static final Long CATEGORY = 21L;

    @Mock private CategoryRepo categories;
    @Mock private ClientRepo clients;
    @Mock private HabitRepo habits;
    @InjectMocks private CategoryServiceImpl service;

    @Test
    void createsPersonalCategoryWithTrimmedNameAndServerOwner() {
        Client owner = Client.builder().id(CLIENT).build();
        when(clients.getReferenceById(CLIENT)).thenReturn(owner);
        when(categories.save(any(Category.class))).thenAnswer(call -> {
            Category saved = call.getArgument(0);
            assertThat(saved.getOwner()).isSameAs(owner);
            return saved;
        });

        var result = service.createPersonal(CLIENT, new CategoryRequest("  Lecture ", "book"));
        assertThat(result.name()).isEqualTo("Lecture");
        assertThat(result.scope()).isEqualTo(VisibleCategoryResponse.Scope.PERSONAL);
        verify(categories).existsByOwner_IdAndNameIgnoreCase(CLIENT, "Lecture");
    }

    @Test
    void mapsConcurrentCaseInsensitiveNameConflict() {
        when(categories.save(any(Category.class))).thenThrow(violation("uk_category_personal_name_lower"));

        assertThatThrownBy(() -> service.createPersonal(CLIENT, new CategoryRequest("Lecture", null)))
                .isInstanceOf(CategoryAlreadyExistsException.class);
    }

    @Test
    void cannotMutateCategoryOutsideOwnerScope() {
        when(categories.findByIdAndOwner_Id(CATEGORY, CLIENT)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updatePersonal(CLIENT, CATEGORY, new CategoryRequest("Lecture", null)))
                .isInstanceOf(CategoryNotFoundException.class);
        assertThatThrownBy(() -> service.deletePersonal(CLIENT, CATEGORY))
                .isInstanceOf(CategoryNotFoundException.class);
        verify(categories, never()).delete(any());
        verify(categories, never()).save(any());
    }

    @Test
    void mapsTheForeignKeyEvenIfAnAssociationAppearedAfterThePrecheck() {
        Category category = Category.builder().id(CATEGORY).name("Lecture").build();
        when(categories.findByIdAndOwner_Id(CATEGORY, CLIENT)).thenReturn(Optional.of(category));
        doThrow(violation("fk_habit_category")).when(categories).flush();

        assertThatThrownBy(() -> service.deletePersonal(CLIENT, CATEGORY))
                .isInstanceOf(CategoryInUseException.class);
        verify(habits).existsByCategory_Id(CATEGORY);
    }

    private DataIntegrityViolationException violation(String name) {
        return new DataIntegrityViolationException("Contrainte de test",
                new ConstraintViolationException("Contrainte de test", new SQLException(), name));
    }
}
