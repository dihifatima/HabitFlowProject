package org.emsi.HabitFlowProject.impl;

import org.emsi.HabitFlowProject.auth.local.MessageResponse;
import org.emsi.HabitFlowProject.controller.dto.CategoryRequest;
import org.emsi.HabitFlowProject.controller.dto.CategoryResponse;
import org.emsi.HabitFlowProject.entity.Category;
import org.emsi.HabitFlowProject.exception.CategoryAlreadyExistsException;
import org.emsi.HabitFlowProject.exception.CategoryNotFoundException;
import org.emsi.HabitFlowProject.repo.CategoryRepo;
import org.emsi.HabitFlowProject.repo.HabitRepo;
import org.emsi.HabitFlowProject.service.impl.CategoryServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CategoryServiceImplTest {

    @Mock
    private CategoryRepo categoryRepository;

    @Mock
    private HabitRepo habitRepository;

    @InjectMocks
    private CategoryServiceImpl service;

    private Category category(Long id, String name, String icon) {
        return Category.builder().id(id).name(name).icon(icon).build();
    }

    // =====================================================================
    // getAll
    // =====================================================================

    @Test
    void getAll_returnsCategoriesMappedToResponsesInRepositoryOrder() {
        when(categoryRepository.findAllByOwnerIsNullOrderByIdAsc())
                .thenReturn(List.of(category(1L, "Sport", "dumbbell"), category(2L, "Santé", null)));

        List<CategoryResponse> result = service.getAll();

        assertThat(result).containsExactly(
                new CategoryResponse(1L, "Sport", "dumbbell"),
                new CategoryResponse(2L, "Santé", null));
    }

    @Test
    void getAll_noCategory_returnsEmptyList() {
        when(categoryRepository.findAllByOwnerIsNullOrderByIdAsc()).thenReturn(List.of());

        assertThat(service.getAll()).isEmpty();
    }

    // =====================================================================
    // getById
    // =====================================================================

    @Test
    void getById_existing_returnsResponse() {
        when(categoryRepository.findByIdAndOwnerIsNull(1L)).thenReturn(Optional.of(category(1L, "Sport", "dumbbell")));

        CategoryResponse result = service.getById(1L);

        assertThat(result.id()).isEqualTo(1L);
        assertThat(result.name()).isEqualTo("Sport");
        assertThat(result.icon()).isEqualTo("dumbbell");
    }

    @Test
    void getById_unknown_throwsCategoryNotFound() {
        when(categoryRepository.findByIdAndOwnerIsNull(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getById(99L))
                .isInstanceOf(CategoryNotFoundException.class)
                .hasMessage("Category not found with id 99");
    }

    // =====================================================================
    // create
    // =====================================================================

    @Test
    void create_success_trimsNameSavesAndReturnsResponseWithGeneratedId() {
        when(categoryRepository.existsByOwnerIsNullAndNameIgnoreCase("Sport")).thenReturn(false);
        when(categoryRepository.save(any(Category.class))).thenAnswer(inv -> {
            Category saved = inv.getArgument(0);
            saved.setId(10L);
            return saved;
        });

        CategoryResponse result = service.create(new CategoryRequest("  Sport  ", "dumbbell"));

        ArgumentCaptor<Category> captor = ArgumentCaptor.forClass(Category.class);
        verify(categoryRepository).save(captor.capture());
        assertThat(captor.getValue().getName()).isEqualTo("Sport");
        assertThat(captor.getValue().getIcon()).isEqualTo("dumbbell");
        assertThat(result).isEqualTo(new CategoryResponse(10L, "Sport", "dumbbell"));
    }

    @Test
    void create_checksDuplicateOnTheTrimmedName() {
        when(categoryRepository.save(any(Category.class))).thenAnswer(inv -> inv.getArgument(0));

        service.create(new CategoryRequest("  Sport ", null));

        verify(categoryRepository).existsByOwnerIsNullAndNameIgnoreCase("Sport");
    }

    @Test
    void create_withoutIcon_savesNullIcon() {
        when(categoryRepository.save(any(Category.class))).thenAnswer(inv -> inv.getArgument(0));

        CategoryResponse result = service.create(new CategoryRequest("Lecture", null));

        assertThat(result.icon()).isNull();
    }

    @Test
    void create_duplicateName_throwsAndSavesNothing() {
        when(categoryRepository.existsByOwnerIsNullAndNameIgnoreCase("sport")).thenReturn(true);

        assertThatThrownBy(() -> service.create(new CategoryRequest("sport", "x")))
                .isInstanceOf(CategoryAlreadyExistsException.class)
                .hasMessage("A category named 'sport' already exists");

        verify(categoryRepository, never()).save(any());
    }

    // =====================================================================
    // update
    // =====================================================================

    @Test
    void update_success_changesNameAndIconThenSaves() {
        Category existing = category(1L, "Sport", "dumbbell");
        when(categoryRepository.findByIdAndOwnerIsNull(1L)).thenReturn(Optional.of(existing));
        when(categoryRepository.existsByOwnerIsNullAndNameIgnoreCaseAndIdNot("Fitness", 1L)).thenReturn(false);
        when(categoryRepository.save(existing)).thenReturn(existing);

        CategoryResponse result = service.update(1L, new CategoryRequest(" Fitness ", "run"));

        assertThat(existing.getName()).isEqualTo("Fitness");
        assertThat(existing.getIcon()).isEqualTo("run");
        assertThat(result).isEqualTo(new CategoryResponse(1L, "Fitness", "run"));
        verify(categoryRepository).save(existing);
    }

    @Test
    void update_sameNameOnSameCategory_isAllowed() {
        Category existing = category(1L, "Sport", "dumbbell");
        when(categoryRepository.findByIdAndOwnerIsNull(1L)).thenReturn(Optional.of(existing));
        // la requête exclut l'id courant : renommer en "Sport" ne doit donc pas être un doublon
        when(categoryRepository.existsByOwnerIsNullAndNameIgnoreCaseAndIdNot("Sport", 1L)).thenReturn(false);
        when(categoryRepository.save(existing)).thenReturn(existing);

        CategoryResponse result = service.update(1L, new CategoryRequest("Sport", "new-icon"));

        assertThat(result.icon()).isEqualTo("new-icon");
    }

    @Test
    void update_nameUsedByAnotherCategory_throwsAndDoesNotSave() {
        Category existing = category(1L, "Sport", "dumbbell");
        when(categoryRepository.findByIdAndOwnerIsNull(1L)).thenReturn(Optional.of(existing));
        when(categoryRepository.existsByOwnerIsNullAndNameIgnoreCaseAndIdNot("Santé", 1L)).thenReturn(true);

        assertThatThrownBy(() -> service.update(1L, new CategoryRequest("Santé", null)))
                .isInstanceOf(CategoryAlreadyExistsException.class)
                .hasMessage("A category named 'Santé' already exists");

        verify(categoryRepository, never()).save(any());
    }

    @Test
    void update_unknownCategory_throwsNotFoundWithoutCheckingDuplicates() {
        when(categoryRepository.findByIdAndOwnerIsNull(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(99L, new CategoryRequest("Sport", null)))
                .isInstanceOf(CategoryNotFoundException.class)
                .hasMessage("Category not found with id 99");

        verify(categoryRepository, never()).existsByOwnerIsNullAndNameIgnoreCaseAndIdNot(anyString(), anyLong());
        verify(categoryRepository, never()).save(any());
    }

    // =====================================================================
    // delete
    // =====================================================================

    @Test
    void delete_existing_deletesEntityAndReturnsMessage() {
        Category existing = category(1L, "Sport", "dumbbell");
        when(categoryRepository.findByIdAndOwnerIsNull(1L)).thenReturn(Optional.of(existing));

        MessageResponse result = service.delete(1L);

        verify(categoryRepository).delete(existing);
        assertThat(result.message()).isEqualTo("Category deleted successfully");
    }

    @Test
    void delete_unknown_throwsNotFoundAndDeletesNothing() {
        when(categoryRepository.findByIdAndOwnerIsNull(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(99L))
                .isInstanceOf(CategoryNotFoundException.class);

        verify(categoryRepository, never()).delete(any());
    }
}
