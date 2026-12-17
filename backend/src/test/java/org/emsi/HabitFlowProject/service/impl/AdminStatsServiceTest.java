package org.emsi.HabitFlowProject.impl;

import org.emsi.HabitFlowProject.controller.dto.AdminStatsResponse;
import org.emsi.HabitFlowProject.enumeration.ClientStatus;
import org.emsi.HabitFlowProject.repo.CategoryRepo;
import org.emsi.HabitFlowProject.repo.ClientRepo;
import org.emsi.HabitFlowProject.service.impl.AdminStatsService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminStatsServiceTest {

    @Mock private ClientRepo clientRepository;
    @Mock private CategoryRepo categoryRepository;
    @InjectMocks private AdminStatsService service;

    @Test
    void computesGlobalIndicators() {
        when(clientRepository.count()).thenReturn(10L);
        when(clientRepository.countByStatus(ClientStatus.ACTIVE)).thenReturn(7L);
        when(clientRepository.countByCreatedAtGreaterThanEqual(any())).thenReturn(3L);
        when(clientRepository.countByCreatedAtBetween(any(), any())).thenReturn(1L);
        when(categoryRepository.count()).thenReturn(4L);

        AdminStatsResponse stats = service.getStats();

        assertThat(stats.totalUsers()).isEqualTo(10);
        assertThat(stats.activeUsers()).isEqualTo(7);
        assertThat(stats.inactiveUsers()).isEqualTo(3);
        assertThat(stats.commonCategories()).isEqualTo(4);
        assertThat(stats.registrationsLast7Days()).hasSize(7);
    }
}