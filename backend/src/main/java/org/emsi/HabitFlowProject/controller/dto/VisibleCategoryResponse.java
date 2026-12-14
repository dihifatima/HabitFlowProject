package org.emsi.HabitFlowProject.controller.dto;

import org.emsi.HabitFlowProject.entity.Category;

public record VisibleCategoryResponse(Long id, String name, String icon, Scope scope) {
    public enum Scope {
        COMMON,
        PERSONAL
    }

    public static VisibleCategoryResponse from(Category category) {
        Scope scope = category.getOwner() == null ? Scope.COMMON : Scope.PERSONAL;
        return new VisibleCategoryResponse(category.getId(), category.getName(), category.getIcon(), scope);
    }
}
