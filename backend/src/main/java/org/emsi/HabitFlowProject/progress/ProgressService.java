package org.emsi.HabitFlowProject.progress;

import lombok.RequiredArgsConstructor;
import org.emsi.HabitFlowProject.progress.BadgeService.BadgeView;
import org.emsi.HabitFlowProject.progress.ProgressDtos.*;
import org.emsi.HabitFlowProject.progress.engine.ProgressEngine;
import org.emsi.HabitFlowProject.progress.engine.ProgressEngine.*;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ProgressService {

    private final ProgressDataSource data;
    private final BadgeService badges;

    public Dashboard dashboard(long userId, String period, LocalDate asOf) {
        final String p = Set.of("day", "month").contains(period) ? period : "week";
        final LocalDate from = switch (p) {
            case "day" -> asOf;
            case "month" -> asOf.withDayOfMonth(1);
            default -> asOf.with(DayOfWeek.MONDAY);
        };
        final LocalDate to = switch (p) {
            case "day" -> asOf;
            case "month" -> asOf.withDayOfMonth(asOf.lengthOfMonth());
            default -> asOf.with(DayOfWeek.SUNDAY);
        };
        List<HabitData> habits = data.loadHabits(userId);

        Summary summary = ProgressEngine.summarize(habits, from, to, asOf);
        LocalDate countTo = to.isAfter(asOf) ? asOf : to;
        int records = habits.stream().mapToInt(h -> h.count(from, countTo)).sum();
        List<BarDto> bars = ProgressEngine.bars(habits, p, from, to, asOf).stream()
                .map(b -> new BarDto(b.label(), b.from(), b.to(), b.summary().rate(),
                        b.summary().successful(), b.summary().eligible()))
                .toList();

        List<HabitProgressDto> progress = new ArrayList<>();
        List<StreakDto> streaks = new ArrayList<>();
        int bestOverall = 0;
        for (HabitData h : habits) {
            Habit info = h.habit();
            ProgressEngine.evaluate(h, ProgressEngine.periodOf(info.frequency(), asOf), asOf)
                    .ifPresent(r -> progress.add(new HabitProgressDto(info.id(), info.title(), info.unit(),
                            info.frequency().name(), r.target(), r.sum(), r.percent(),
                            r.success() ? "REACHED" : "IN_PROGRESS")));
            Streak st = ProgressEngine.streak(h, asOf);
            streaks.add(new StreakDto(info.id(), info.title(), info.frequency().name(), st.current(), st.best()));
            bestOverall = Math.max(bestOverall, st.best());
        }
        StreakDto bestCurrent = streaks.stream()
                .max(Comparator.comparingInt(StreakDto::current).thenComparingInt(StreakDto::best))
                .filter(s -> s.current() > 0)
                .orElse(null);

        List<BadgeDto> fresh = badges.award(userId, bestOverall, asOf).stream().map(this::toDto).toList();
        return new Dashboard(p, from, to, summary.rate(), summary.successful(), summary.eligible(),
                summary.missed(), records, bars, progress, streaks, bestCurrent, fresh);
    }

    public BadgesResponse badges(long userId, LocalDate asOf) {
        int best = data.loadHabits(userId).stream()
                .mapToInt(h -> ProgressEngine.streak(h, asOf).best()).max().orElse(0);
        List<BadgeDto> fresh = badges.award(userId, best, asOf).stream().map(this::toDto).toList();
        List<BadgeDto> all = badges.catalogue(userId).stream().map(this::toDto).toList();
        return new BadgesResponse(best, all, fresh);
    }

    public HistoryResponse history(long userId, String habitId, LocalDate from, LocalDate to,
                                   int page, int size, LocalDate asOf) {
        var result = data.history(userId, habitId, from, to, page, size);
        List<HistoryItem> items = result.rows().stream()
                .map(r -> new HistoryItem(r.id(), r.habitId(), r.habitTitle(), r.unit(), r.date(), r.quantity()))
                .toList();

        List<HabitData> habits = data.loadHabits(userId).stream()
                .filter(h -> habitId == null || h.habit().id().equals(habitId)).toList();
        LocalDate end = to != null && to.isBefore(asOf) ? to : asOf;
        LocalDate start = from != null ? from : end.minusDays(29);
        if (start.isAfter(end)) start = end;
        if (start.isBefore(end.minusDays(91))) start = end.minusDays(91);

        List<DayStatus> days = new ArrayList<>();
        for (LocalDate d = end; !d.isBefore(start); d = d.minusDays(1)) {
            final LocalDate day = d;
            List<PeriodResult> results = habits.stream()
                    .map(h -> ProgressEngine.evaluate(h,
                            ProgressEngine.periodOf(h.habit().frequency(), day), asOf))
                    .flatMap(Optional::stream).toList();
            String status = results.isEmpty() ? "NONE"
                    : results.stream().allMatch(PeriodResult::success) ? "SUCCESS" : "INCOMPLETE";
            days.add(new DayStatus(day, status));
        }
        int totalPages = (int) Math.ceil(result.total() / (double) size);
        return new HistoryResponse(items, days, page, size, result.total(), totalPages);
    }

    private BadgeDto toDto(BadgeView b) {
        return new BadgeDto(b.code(), b.label(), b.description(), b.threshold(),
                b.awardedOn() != null, b.awardedOn());
    }
}