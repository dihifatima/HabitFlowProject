package org.emsi.HabitFlowProject.progress;

import org.emsi.HabitFlowProject.progress.BadgeService.BadgeView;
import org.emsi.HabitFlowProject.progress.ProgressDataSource.HistoryPage;
import org.emsi.HabitFlowProject.progress.ProgressDataSource.HistoryRow;
import org.emsi.HabitFlowProject.progress.ProgressDtos.BadgeDto;
import org.emsi.HabitFlowProject.progress.ProgressDtos.BarDto;
import org.emsi.HabitFlowProject.progress.ProgressDtos.DayStatus;
import org.emsi.HabitFlowProject.progress.ProgressDtos.HabitProgressDto;
import org.emsi.HabitFlowProject.progress.engine.ProgressEngine.Entry;
import org.emsi.HabitFlowProject.progress.engine.ProgressEngine.Frequency;
import org.emsi.HabitFlowProject.progress.engine.ProgressEngine.Goal;
import org.emsi.HabitFlowProject.progress.engine.ProgressEngine.Habit;
import org.emsi.HabitFlowProject.progress.engine.ProgressEngine.HabitData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProgressServiceTest {
    private static final long USER_ID = 17L;
    private static final LocalDate AS_OF = LocalDate.of(2026, 11, 10);
    private static final LocalDate PREVIOUS_DAY = AS_OF.minusDays(1);

    @Mock private ProgressDataSource data;
    @Mock private BadgeService badges;
    @InjectMocks private ProgressService service;

    @Test
    void dailyDashboardShowsAchievedAndInProgressHabitsAndAwardsTheBestStreak() {
        when(data.loadHabits(USER_ID)).thenReturn(List.of(
                daily("reading", PREVIOUS_DAY, new Entry(PREVIOUS_DAY, BigDecimal.ONE),
                        new Entry(AS_OF, BigDecimal.valueOf(2))),
                daily("walking", PREVIOUS_DAY, new Entry(AS_OF, new BigDecimal("0.25")))));
        when(badges.award(USER_ID, 2, AS_OF))
                .thenReturn(List.of(new BadgeView("FIRST_STEP", "First step", "First success", 1, AS_OF)));

        var dashboard = service.dashboard(USER_ID, "day", AS_OF);

        assertThat(dashboard.period()).isEqualTo("day");
        assertThat(dashboard.from()).isEqualTo(AS_OF);
        assertThat(dashboard.to()).isEqualTo(AS_OF);
        assertThat(dashboard.totalRecords()).isEqualTo(2);
        assertThat(dashboard.rate()).isEqualTo(50);
        assertThat(dashboard.habits()).extracting(HabitProgressDto::status)
                .containsExactly("REACHED", "IN_PROGRESS");
        assertThat(dashboard.habits()).extracting(HabitProgressDto::percent).containsExactly(100, 25);
        assertThat(dashboard.bestCurrent().habitId()).isEqualTo("reading");
        assertThat(dashboard.bestCurrent().current()).isEqualTo(2);
        assertThat(dashboard.newBadges()).extracting(BadgeDto::code).containsExactly("FIRST_STEP");
    }

    @Test
    void monthlyDashboardEndsAtTheCalendarBoundaryAndExcludesFutureRecords() {
        when(data.loadHabits(USER_ID)).thenReturn(List.of(daily("reading", PREVIOUS_DAY,
                new Entry(PREVIOUS_DAY, BigDecimal.ONE), new Entry(AS_OF.plusDays(1), BigDecimal.ONE))));
        var dashboard = service.dashboard(USER_ID, "month", AS_OF);

        assertThat(dashboard.from()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(dashboard.to()).isEqualTo(LocalDate.of(2026, 11, 30));
        assertThat(dashboard.totalRecords()).isEqualTo(1);
        assertThat(dashboard.bars()).extracting(BarDto::label)
                .containsExactly("1–5", "6–10", "11–15", "16–20", "21–25", "26–30");
        assertThat(dashboard.bars().getLast().rate()).isNull();
    }

    @Test
    void badgesListKeepsLockedAndAwardedBadgesDistinct() {
        when(data.loadHabits(USER_ID)).thenReturn(List.of(daily("reading", AS_OF)));
        var earned = new BadgeView("FIRST_STEP", "First step", "First success", 1, PREVIOUS_DAY);
        var locked = new BadgeView("STREAK_3", "Three", "Three successes", 3, null);
        when(badges.catalogue(USER_ID)).thenReturn(List.of(earned, locked));

        var result = service.badges(USER_ID, AS_OF);

        assertThat(result.bestStreak()).isZero();
        assertThat(result.newBadges()).isEmpty();
        assertThat(result.badges()).extracting(BadgeDto::obtained).containsExactly(true, false);
        assertThat(result.badges()).extracting(BadgeDto::awardedOn).containsExactly(PREVIOUS_DAY, null);
        verify(badges).award(USER_ID, 0, AS_OF);
    }

    @Test
    void filteredHistoryKeepsPaginationAndDeterminesDaysFromTheSelectedHabit() {
        LocalDate beforeTracking = PREVIOUS_DAY.minusDays(1);
        when(data.loadHabits(USER_ID)).thenReturn(List.of(
                daily("reading", PREVIOUS_DAY, new Entry(PREVIOUS_DAY, BigDecimal.ONE)),
                daily("walking", AS_OF, new Entry(AS_OF, BigDecimal.ONE))));
        when(data.history(USER_ID, "reading", beforeTracking, AS_OF.plusDays(3), 1, 2))
                .thenReturn(new HistoryPage(List.of(
                        new HistoryRow("entry", "reading", "reading", "pages", PREVIOUS_DAY, BigDecimal.ONE)), 5));

        var history = service.history(USER_ID, "reading", beforeTracking, AS_OF.plusDays(3), 1, 2, AS_OF);

        assertThat(history.page()).isEqualTo(1);
        assertThat(history.totalElements()).isEqualTo(5);
        assertThat(history.totalPages()).isEqualTo(3);
        assertThat(history.items()).singleElement().satisfies(item -> {
            assertThat(item.id()).isEqualTo("entry");
            assertThat(item.quantity()).isEqualByComparingTo(BigDecimal.ONE);
        });
        assertThat(history.days()).containsExactly(new DayStatus(AS_OF, "INCOMPLETE"),
                new DayStatus(PREVIOUS_DAY, "SUCCESS"), new DayStatus(beforeTracking, "NONE"));
    }

    @Test
    void historyLimitsTheCalendarToNinetyTwoDaysEndingAtTheRequestedDate() {
        LocalDate end = AS_OF.minusDays(1);
        LocalDate start = end.minusDays(120);
        when(data.history(USER_ID, null, start, end, 0, 30)).thenReturn(new HistoryPage(List.of(), 0));

        var history = service.history(USER_ID, null, start, end, 0, 30, AS_OF);

        assertThat(history.totalPages()).isZero();
        assertThat(history.days()).hasSize(92);
        assertThat(history.days().getFirst()).isEqualTo(new DayStatus(end, "NONE"));
        assertThat(history.days().getLast()).isEqualTo(new DayStatus(end.minusDays(91), "NONE"));
    }

    @Test
    void futureOnlyFilterReturnsAnEmptyPageWithTheCurrentDayInTheCalendar() {
        LocalDate from = AS_OF.plusDays(3);
        when(data.history(USER_ID, null, from, null, 0, 30)).thenReturn(new HistoryPage(List.of(), 0));

        var history = service.history(USER_ID, null, from, null, 0, 30, AS_OF);

        assertThat(history.items()).isEmpty();
        assertThat(history.days()).containsExactly(new DayStatus(AS_OF, "NONE"));
    }

    private static HabitData daily(String id, LocalDate start, Entry... entries) {
        return new HabitData(new Habit(id, id, "pages", Frequency.DAILY, start, null),
                List.of(new Goal(BigDecimal.ONE, start, null)), List.of(entries));
    }
}
