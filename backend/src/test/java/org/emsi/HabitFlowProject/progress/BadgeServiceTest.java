package org.emsi.HabitFlowProject.progress;

import org.emsi.HabitFlowProject.progress.BadgeService.BadgeView;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.sql.Date;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BadgeServiceTest {
    @Mock private JdbcTemplate jdbc;
    @InjectMocks private BadgeService service;

    @Test
    void reportsOnlyBadgesInsertedByThisRequestWhenAnAwardRaces() {
        long userId = 11L;
        LocalDate today = LocalDate.of(2026, 11, 10);
        var alreadyAwarded = new BadgeView("FIRST_STEP", "First", "One period", 1, today.minusDays(3));
        var concurrentAward = new BadgeView("STREAK_3", "Three", "Three periods", 3, null);
        var earned = new BadgeView("STREAK_7", "Seven", "Seven periods", 7, null);
        var locked = new BadgeView("STREAK_14", "Fourteen", "Fourteen periods", 14, null);
        when(jdbc.query(anyString(), ArgumentMatchers.<RowMapper<BadgeView>>any(), eq(userId)))
                .thenReturn(List.of(alreadyAwarded, concurrentAward, earned, locked));
        Date awardDate = Date.valueOf(today);
        when(jdbc.update(anyString(), eq(userId), eq("STREAK_3"), eq(awardDate))).thenReturn(0);
        when(jdbc.update(anyString(), eq(userId), eq("STREAK_7"), eq(awardDate))).thenReturn(1);

        var fresh = service.award(userId, 7, today);

        assertThat(fresh).containsExactly(new BadgeView("STREAK_7", "Seven", "Seven periods", 7, today));
        verify(jdbc, never()).update(anyString(), eq(userId), eq("FIRST_STEP"), eq(awardDate));
        verify(jdbc, never()).update(anyString(), eq(userId), eq("STREAK_14"), eq(awardDate));
    }
}
