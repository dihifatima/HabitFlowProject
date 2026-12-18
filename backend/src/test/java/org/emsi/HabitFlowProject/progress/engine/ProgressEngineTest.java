package org.emsi.HabitFlowProject.progress;

import org.emsi.HabitFlowProject.progress.engine.ProgressEngine;
import org.emsi.HabitFlowProject.progress.engine.ProgressEngine.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ProgressEngineTest {

    private static final LocalDate TODAY = LocalDate.parse("2026-11-20");
    private static final Habit WATER = new Habit("1", "Eau", "L", Frequency.DAILY, LocalDate.parse("2026-11-16"), null);
    private static final List<Goal> TWO_L = List.of(new Goal(new BigDecimal("2"), LocalDate.parse("2026-11-16"), null));

    private static LocalDate d(int day) { return LocalDate.of(2026, 11, day); }

    private static HabitData data(List<Goal> goals, Entry... entries) {
        return new HabitData(WATER, goals, List.of(entries));
    }

    private static Entry e(int day, String q) { return new Entry(d(day), new BigDecimal(q)); }

    @ParameterizedTest
    @CsvSource({"1,50,false", "1.5,75,false", "2,100,true", "3,100,true"})
    void waterProgressionR2(String quantity, int percent, boolean success) {
        PeriodResult r = ProgressEngine.evaluate(data(TWO_L, e(20, quantity)),
                ProgressEngine.periodOf(Frequency.DAILY, TODAY), TODAY).orElseThrow();
        assertThat(r.percent()).isEqualTo(percent);
        assertThat(r.success()).isEqualTo(success);
    }

    @Test
    void openDayDoesNotBreakTheStreak() {
        HabitData x = data(TWO_L, e(16, "2"), e(17, "2"), e(18, "2"), e(19, "2"));
        assertThat(ProgressEngine.streak(x, TODAY)).isEqualTo(new Streak(4, 4));
    }

    @Test
    void closedMissedDayBreaksThenStreakResumes() {
        HabitData x = data(TWO_L, e(16, "2"), e(17, "2"), e(19, "2"), e(20, "2"));
        assertThat(ProgressEngine.streak(x, TODAY)).isEqualTo(new Streak(2, 2));
    }

    @Test
    void openWeekIsNotInTheWeeklyStreakUntilClosed() {
        Habit run = new Habit("3", "Marche", "séance", Frequency.WEEKLY, d(16), null);
        List<Goal> goals = List.of(new Goal(new BigDecimal("3"), d(16), null));
        HabitData w = new HabitData(run, goals, List.of(e(16, "1"), e(17, "1"), e(18, "1")));
        assertThat(ProgressEngine.evaluate(w, ProgressEngine.periodOf(Frequency.WEEKLY, TODAY), TODAY)
                .orElseThrow().percent()).isEqualTo(100);
        assertThat(ProgressEngine.streak(w, TODAY)).isEqualTo(new Streak(0, 0));
        assertThat(ProgressEngine.streak(w, d(23))).isEqualTo(new Streak(1, 1));
    }

    @Test
    void goalChangeKeepsThePreviousThreshold() {
        List<Goal> goals = List.of(new Goal(new BigDecimal("2"), d(16), d(21)),
                new Goal(new BigDecimal("2.5"), d(21), null));
        HabitData x = data(goals, e(20, "2"), e(21, "2"));
        assertThat(ProgressEngine.evaluate(x, ProgressEngine.periodOf(Frequency.DAILY, d(20)), d(21))
                .orElseThrow().success()).isTrue();
        assertThat(ProgressEngine.evaluate(x, ProgressEngine.periodOf(Frequency.DAILY, d(21)), d(21))
                .orElseThrow().success()).isFalse();
    }

    @Test
    void noGoalGivesNullRate() {
        assertThat(ProgressEngine.summarize(List.of(data(List.of())), TODAY, TODAY, TODAY).rate()).isNull();
    }

    @Test
    void twoDailyHabitsOneSuccessfulGivesFiftyPercent() {
        Habit read = new Habit("2", "Lire", "p", Frequency.DAILY, d(16), null);
        HabitData done = data(TWO_L, e(20, "2"));
        HabitData notDone = new HabitData(read, List.of(new Goal(new BigDecimal("20"), d(16), null)), List.of());
        assertThat(ProgressEngine.summarize(List.of(done, notDone), TODAY, TODAY, TODAY).rate()).isEqualTo(50);
    }

    @Test
    void barsCoverWeekAndMonthAndHideFuturePeriods() {
        HabitData x = data(TWO_L, e(20, "2"));
        List<Bar> week = ProgressEngine.bars(List.of(x), "week", d(16), d(22), TODAY);
        assertThat(week).hasSize(7);
        assertThat(week.get(6).summary().rate()).isNull();
        List<Bar> month = ProgressEngine.bars(List.of(x), "month", d(1), d(30), TODAY);
        assertThat(month).hasSize(6);
        assertThat(month.get(5).label()).isEqualTo("26–30");
    }
}