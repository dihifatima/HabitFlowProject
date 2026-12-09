// CategoryResponse.java
package org.emsi.HabitFlowProject.controller.dto;

import lombok.Builder;

@Builder
public record CategoryResponse(Long id, String name, String icon) {}
