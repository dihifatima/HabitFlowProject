package org.emsi.HabitFlowProject.service.impl;

import lombok.RequiredArgsConstructor;
import org.emsi.HabitFlowProject.controller.dto.AdminStatsResponse;
import org.emsi.HabitFlowProject.controller.dto.AdminStatsResponse.DailyCount;
import org.emsi.HabitFlowProject.enumeration.ClientStatus;
import org.emsi.HabitFlowProject.repo.CategoryRepo;
import org.emsi.HabitFlowProject.repo.ClientRepo;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AdminStatsService {

    private final ClientRepo clientRepository;
    private final CategoryRepo categoryRepository;

    @Transactional(readOnly = true)
    public AdminStatsResponse getStats() {
        LocalDate today = LocalDate.now();
        List<DailyCount> days = new ArrayList<>();
        for (int i = 6; i >= 0; i--) {
            LocalDate day = today.minusDays(i);
            days.add(new DailyCount(day,
                    clientRepository.countByCreatedAtBetween(day.atStartOfDay(), day.plusDays(1).atStartOfDay())));
        }
        long total = clientRepository.count();
        long active = clientRepository.countByStatus(ClientStatus.ACTIVE);
        return new AdminStatsResponse(
                total,
                active,
                total - active,
                clientRepository.countByCreatedAtGreaterThanEqual(LocalDateTime.now().minusDays(7)),
                clientRepository.countByCreatedAtGreaterThanEqual(LocalDateTime.now().minusDays(30)),
                categoryRepository.count(),
                days);
    }
}