package org.emsi.HabitFlowProject.service.impl;

import lombok.RequiredArgsConstructor;
import org.emsi.HabitFlowProject.auth.local.MessageResponse;
import org.emsi.HabitFlowProject.controller.dto.CategoryRequest;
import org.emsi.HabitFlowProject.controller.dto.CategoryResponse;
import org.emsi.HabitFlowProject.controller.dto.VisibleCategoryResponse;
import org.emsi.HabitFlowProject.entity.Category;
import org.emsi.HabitFlowProject.exception.CategoryAlreadyExistsException;
import org.emsi.HabitFlowProject.exception.CategoryInUseException;
import org.emsi.HabitFlowProject.exception.CategoryNotFoundException;
import org.emsi.HabitFlowProject.repo.CategoryRepo;
import org.emsi.HabitFlowProject.repo.ClientRepo;
import org.emsi.HabitFlowProject.repo.HabitRepo;
import org.emsi.HabitFlowProject.service.facade.CategoryService;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CategoryServiceImpl implements CategoryService {
    private static final String COMMON_NAME_INDEX = "uk_category_common_name_lower";
    private static final String PERSONAL_NAME_INDEX = "uk_category_personal_name_lower";
    private static final String HABIT_CATEGORY_FK = "fk_habit_category";

    private final CategoryRepo categoryRepository;
    private final ClientRepo clientRepository;
    private final HabitRepo habitRepository;

    @Override
    @Transactional(readOnly = true)
    public List<CategoryResponse> getAll() {
        return categoryRepository.findAllByOwnerIsNullOrderByIdAsc().stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public CategoryResponse getById(Long id) {
        return toResponse(findCommonCategory(id));
    }

    @Override
    @Transactional
    public CategoryResponse create(CategoryRequest request) {
        String name = request.name().trim();
        if (categoryRepository.existsByOwnerIsNullAndNameIgnoreCase(name)) {
            throw new CategoryAlreadyExistsException(name);
        }
        Category category = Category.builder()
                .name(name)
                .icon(request.icon())
                .build();
        return toResponse(saveCategory(category, COMMON_NAME_INDEX));
    }

    @Override
    @Transactional
    public CategoryResponse update(Long id, CategoryRequest request) {
        Category category = findCommonCategory(id);
        String name = request.name().trim();
        if (categoryRepository.existsByOwnerIsNullAndNameIgnoreCaseAndIdNot(name, id)) {
            throw new CategoryAlreadyExistsException(name);
        }
        category.setName(name);
        category.setIcon(request.icon());
        return toResponse(saveCategory(category, COMMON_NAME_INDEX));
    }

    @Override
    @Transactional
    public MessageResponse delete(Long id) {
        deleteCategory(findCommonCategory(id));
        return new MessageResponse("Category deleted successfully");
    }

    @Override
    @Transactional(readOnly = true)
    public List<VisibleCategoryResponse> getVisible(Long ownerId) {
        return categoryRepository.findVisible(ownerId).stream().map(VisibleCategoryResponse::from).toList();
    }

    @Override
    @Transactional
    public VisibleCategoryResponse createPersonal(Long ownerId, CategoryRequest request) {
        String name = request.name().trim();
        if (categoryRepository.existsByOwner_IdAndNameIgnoreCase(ownerId, name)) {
            throw new CategoryAlreadyExistsException(name);
        }
        Category category = Category.builder()
                .owner(clientRepository.getReferenceById(ownerId))
                .name(name)
                .icon(request.icon())
                .build();
        return VisibleCategoryResponse.from(saveCategory(category, PERSONAL_NAME_INDEX));
    }

    @Override
    @Transactional
    public VisibleCategoryResponse updatePersonal(Long ownerId, Long id, CategoryRequest request) {
        Category category = findPersonalCategory(ownerId, id);
        String name = request.name().trim();
        if (categoryRepository.existsByOwner_IdAndNameIgnoreCaseAndIdNot(ownerId, name, id)) {
            throw new CategoryAlreadyExistsException(name);
        }
        category.setName(name);
        category.setIcon(request.icon());
        return VisibleCategoryResponse.from(saveCategory(category, PERSONAL_NAME_INDEX));
    }

    @Override
    @Transactional
    public void deletePersonal(Long ownerId, Long id) {
        deleteCategory(findPersonalCategory(ownerId, id));
    }

    private Category findCommonCategory(Long id) {
        return categoryRepository.findByIdAndOwnerIsNull(id)
                .orElseThrow(() -> new CategoryNotFoundException(id));
    }

    private Category findPersonalCategory(Long ownerId, Long id) {
        return categoryRepository.findByIdAndOwner_Id(id, ownerId)
                .orElseThrow(() -> new CategoryNotFoundException(id));
    }

    private Category saveCategory(Category category, String nameIndex) {
        try {
            Category saved = categoryRepository.save(category);
            categoryRepository.flush();
            return saved;
        } catch (DataIntegrityViolationException exception) {
            if (violates(exception, nameIndex)) {
                throw new CategoryAlreadyExistsException(category.getName());
            }
            throw exception;
        }
    }

    private void deleteCategory(Category category) {
        if (habitRepository.existsByCategory_Id(category.getId())) {
            throw categoryInUse();
        }
        try {
            categoryRepository.delete(category);
            categoryRepository.flush();
        } catch (DataIntegrityViolationException exception) {
            if (violates(exception, HABIT_CATEGORY_FK)) {
                throw categoryInUse();
            }
            throw exception;
        }
    }

    private CategoryInUseException categoryInUse() {
        return new CategoryInUseException("Une catégorie liée à une habitude doit être conservée.");
    }

    private boolean violates(DataIntegrityViolationException exception, String constraintName) {
        for (Throwable cause = exception.getCause(); cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation
                    && constraintName.equals(violation.getConstraintName())) {
                return true;
            }
        }
        return false;
    }

    private CategoryResponse toResponse(Category c) {
        return CategoryResponse.builder().id(c.getId()).name(c.getName()).icon(c.getIcon()).build();
    }
}
