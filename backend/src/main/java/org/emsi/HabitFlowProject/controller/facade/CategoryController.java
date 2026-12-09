package org.emsi.HabitFlowProject.controller.facade;


import lombok.RequiredArgsConstructor;
import org.emsi.HabitFlowProject.controller.dto.CategoryResponse;
import org.emsi.HabitFlowProject.service.facade.CategoryService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/categories")
@RequiredArgsConstructor
@PreAuthorize("hasAnyAuthority('ADMIN', 'CLIENT')")
public class CategoryController {

    private final CategoryService categoryService;

    @GetMapping
    public ResponseEntity<List<CategoryResponse>> getAll() {
        return ResponseEntity.ok(categoryService.getAll());
    }
}