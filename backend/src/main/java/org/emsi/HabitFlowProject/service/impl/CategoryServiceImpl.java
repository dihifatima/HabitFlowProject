// service/impl/CategoryServiceImpl.java
package org.emsi.HabitFlowProject.service.impl;

import lombok.RequiredArgsConstructor;
import org.emsi.HabitFlowProject.auth.local.MessageResponse;
import org.emsi.HabitFlowProject.controller.dto.CategoryRequest;
import org.emsi.HabitFlowProject.controller.dto.CategoryResponse;
import org.emsi.HabitFlowProject.entity.Category;
import org.emsi.HabitFlowProject.exception.CategoryAlreadyExistsException;
import org.emsi.HabitFlowProject.exception.CategoryNotFoundException;
import org.emsi.HabitFlowProject.repo.CategoryRepo;
import org.emsi.HabitFlowProject.service.facade.CategoryService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CategoryServiceImpl implements CategoryService {

    private final CategoryRepo categoryRepository;
    // private final HabitRepository habitRepository;   // à activer avec l'entité Habit

    @Override
    @Transactional(readOnly = true)
    public List<CategoryResponse> getAll() {
        return categoryRepository.findAllByOrderByIdAsc().stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public CategoryResponse getById(Long id) {
        return toResponse(findCategory(id));
    }

    @Override
    @Transactional
    public CategoryResponse create(CategoryRequest request) {
        String name = request.name().trim();
        if (categoryRepository.existsByNameIgnoreCase(name)) {
            throw new CategoryAlreadyExistsException(name);
        }
        Category category = Category.builder()
                .name(name)
                .icon(request.icon())
                .build();
        return toResponse(categoryRepository.save(category));
    }

    @Override
    @Transactional
    public CategoryResponse update(Long id, CategoryRequest request) {
        Category category = findCategory(id);
        String name = request.name().trim();
        if (categoryRepository.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw new CategoryAlreadyExistsException(name);
        }
        category.setName(name);
        category.setIcon(request.icon());
        return toResponse(categoryRepository.save(category));
    }

    @Override
    @Transactional
    public MessageResponse delete(Long id) {
        Category category = findCategory(id);

        // Règle de ton design : "Une catégorie liée à une habitude doit être conservée"
        // if (habitRepository.existsByCategoryId(id)) {
        //     throw new CategoryInUseException("This category is used by at least one habit and must be kept");
        // }

        categoryRepository.delete(category);
        return new MessageResponse("Category deleted successfully");
    }

    private Category findCategory(Long id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new CategoryNotFoundException(id));
    }

    private CategoryResponse toResponse(Category c) {
        return CategoryResponse.builder().id(c.getId()).name(c.getName()).icon(c.getIcon()).build();
    }
}