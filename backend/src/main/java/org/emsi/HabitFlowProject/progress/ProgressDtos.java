package org.emsi.HabitFlowProject.progress;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class ProgressDtos {

    private ProgressDtos() {}

    public record BarDto(String label, LocalDate from, LocalDate to, Integer rate, int successful, int eligible) {}

    public record HabitProgressDto(String id, String title, String unit, String frequency,
                                   BigDecimal target, BigDecimal sum, int percent, String status) {}

    public record StreakDto(String habitId, String title, String frequency, int current, int best) {}

    public record BadgeDto(String code, String label, String description, int threshold,
                           boolean obtained, LocalDate awardedOn) {}

    public record Dashboard(String period, LocalDate from, LocalDate to, Integer rate,
                            int successful, int eligible, int missed, int totalRecords,
                            List<BarDto> bars, List<HabitProgressDto> habits,
                            List<StreakDto> streaks, StreakDto bestCurrent, List<BadgeDto> newBadges) {}

    public record BadgesResponse(int bestStreak, List<BadgeDto> badges, List<BadgeDto> newBadges) {}

    public record HistoryItem(String id, String habitId, String habitTitle, String unit,
                              LocalDate date, BigDecimal quantity) {}

    public record DayStatus(LocalDate date, String status) {}

    public record HistoryResponse(List<HistoryItem> items, List<DayStatus> days,
                                  int page, int size, long totalElements, int totalPages) {}
}