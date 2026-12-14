package org.emsi.HabitFlowProject.service.facade;


import org.emsi.HabitFlowProject.auth.local.MessageResponse;
import org.emsi.HabitFlowProject.controller.dto.CategoryRequest;
import org.emsi.HabitFlowProject.controller.dto.CategoryResponse;
import org.emsi.HabitFlowProject.controller.dto.VisibleCategoryResponse;

import java.util.List;

public interface CategoryService {
    List<CategoryResponse> getAll();
    CategoryResponse getById(Long id);
    CategoryResponse create(CategoryRequest request);
    CategoryResponse update(Long id, CategoryRequest request);
    MessageResponse delete(Long id);
    List<VisibleCategoryResponse> getVisible(Long ownerId);
    VisibleCategoryResponse createPersonal(Long ownerId, CategoryRequest request);
    VisibleCategoryResponse updatePersonal(Long ownerId, Long id, CategoryRequest request);
    void deletePersonal(Long ownerId, Long id);
}
