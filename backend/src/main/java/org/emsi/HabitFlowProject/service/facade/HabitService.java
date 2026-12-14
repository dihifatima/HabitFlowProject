package org.emsi.HabitFlowProject.service.facade;

import org.emsi.HabitFlowProject.controller.dto.HabitCreateRequest;
import org.emsi.HabitFlowProject.controller.dto.HabitPageResponse;
import org.emsi.HabitFlowProject.controller.dto.HabitResponse;
import org.emsi.HabitFlowProject.controller.dto.HabitUpdateRequest;
import org.emsi.HabitFlowProject.enumeration.HabitState;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface HabitService {
    HabitPageResponse getAll(Long ownerId, String query, Long categoryId, HabitState state, Pageable pageable);
    HabitResponse getById(Long ownerId, UUID id);
    HabitResponse create(Long ownerId, HabitCreateRequest request);
    HabitResponse update(Long ownerId, UUID id, HabitUpdateRequest request);
    void delete(Long ownerId, UUID id);
}
