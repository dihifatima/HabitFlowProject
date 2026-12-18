package org.emsi.HabitFlowProject.progress.engine;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;

/** Séries, progression et bilans (règles RG04 à RG08). Aucune dépendance Spring. */
public final class ProgressEngine {

    private ProgressEngine() {}

    public enum Frequency {
        DAILY, WEEKLY;

        public static Frequency of(String value) {
            return "WEEKLY".equalsIgnoreCase(value) ? WEEKLY : DAILY;
        }
    }

    public record Habit(String id, String title, String unit, Frequency frequency,
                        LocalDate startDate, LocalDate archivedOn) {}

    /** Cible valable de validFrom (inclus) à validUntil (exclu, null = ouverte). */
    public record Goal(BigDecimal target, LocalDate validFrom, LocalDate validUntil) {}

    public record Entry(LocalDate date, BigDecimal quantity) {}

    public record Period(LocalDate start, LocalDate end) {}

    public record PeriodResult(Period period, BigDecimal sum, BigDecimal target,
                               int percent, boolean success, boolean closed) {}

    public record Streak(int current, int best) {}

    public record Summary(Integer rate, int successful, int eligible, int missed) {}

    public record Bar(String label, LocalDate from, LocalDate to, Summary summary) {}

    public static final class HabitData {
        private final Habit habit;
        private final List<Goal> goals;
        private final TreeMap<LocalDate, BigDecimal> sums = new TreeMap<>();
        private final TreeMap<LocalDate, Integer> counts = new TreeMap<>();

        public HabitData(Habit habit, List<Goal> goals, List<Entry> entries) {
            this.habit = habit;
            this.goals = goals;
            for (Entry e : entries) {
                sums.merge(e.date(), e.quantity(), BigDecimal::add);
                counts.merge(e.date(), 1, Integer::sum);
            }
        }

        public Habit habit() { return habit; }

        BigDecimal sum(LocalDate lo, LocalDate hi) {
            if (hi.isBefore(lo)) return BigDecimal.ZERO;
            return sums.subMap(lo, true, hi, true).values().stream()
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
        }

        public int count(LocalDate lo, LocalDate hi) {
            if (hi.isBefore(lo)) return 0;
            return counts.subMap(lo, true, hi, true).values().stream().mapToInt(Integer::intValue).sum();
        }

        Optional<Goal> goalAt(LocalDate day) {
            return goals.stream()
                    .filter(g -> !g.validFrom().isAfter(day)
                            && (g.validUntil() == null || day.isBefore(g.validUntil())))
                    .findFirst();
        }
    }

    public static Period periodOf(Frequency f, LocalDate day) {
        return f == Frequency.DAILY
                ? new Period(day, day)
                : new Period(day.with(DayOfWeek.MONDAY), day.with(DayOfWeek.SUNDAY));
    }

    private static Period next(Period p) {
        return new Period(p.end().plusDays(1), p.end().plusDays(p.end().equals(p.start()) ? 1 : 7));
    }

    /** Résultat de la période, ou vide si elle est hors suivi ou sans cible (RG04, RG06). */
    public static Optional<PeriodResult> evaluate(HabitData d, Period p, LocalDate asOf) {
        Habit h = d.habit();
        if (p.end().isBefore(h.startDate())) return Optional.empty();
        if (h.archivedOn() != null && !p.start().isBefore(h.archivedOn())) return Optional.empty();
        LocalDate lo = p.start().isBefore(h.startDate()) ? h.startDate() : p.start();
        LocalDate hi = h.archivedOn() != null && h.archivedOn().minusDays(1).isBefore(p.end())
                ? h.archivedOn().minusDays(1) : p.end();
        Optional<Goal> goal = d.goalAt(lo);
        if (goal.isEmpty() || goal.get().target().signum() <= 0) return Optional.empty();
        BigDecimal target = goal.get().target();
        BigDecimal sum = d.sum(lo, hi);
        int percent = Math.min(100, sum.multiply(BigDecimal.valueOf(100))
                .divide(target, 0, RoundingMode.HALF_UP).intValue());
        return Optional.of(new PeriodResult(p, sum, target, percent,
                sum.compareTo(target) >= 0, p.end().isBefore(asOf)));
    }

    /** Série actuelle et meilleure série (RG07) : le jour ou la semaine ouverte ne casse jamais la série. */
    public static Streak streak(HabitData d, LocalDate asOf) {
        Habit h = d.habit();
        int run = 0, best = 0;
        Period p = periodOf(h.frequency(), h.startDate());
        while (!p.start().isAfter(asOf)) {
            Optional<PeriodResult> r = evaluate(d, p, asOf);
            if (r.isPresent()) {
                PeriodResult x = r.get();
                if (x.success()) {
                    if (h.frequency() == Frequency.DAILY || x.closed()) run++;
                    best = Math.max(best, run);
                } else if (x.closed()) {
                    run = 0;
                }
            }
            p = next(p);
        }
        return new Streak(run, best);
    }

    /** Périodes dont la fin est dans [from, to] et déjà atteinte par asOf (RG08). */
    public static Summary summarize(List<HabitData> habits, LocalDate from, LocalDate to, LocalDate asOf) {
        LocalDate last = to.isAfter(asOf) ? asOf : to;
        int ok = 0, eligible = 0, missed = 0;
        for (HabitData d : habits) {
            Period p = periodOf(d.habit().frequency(), from);
            while (!p.start().isAfter(last)) {
                if (!p.end().isBefore(from) && !p.end().isAfter(last)) {
                    Optional<PeriodResult> r = evaluate(d, p, asOf);
                    if (r.isPresent()) {
                        eligible++;
                        if (r.get().success()) ok++;
                        else if (r.get().closed()) missed++;
                    }
                }
                p = next(p);
            }
        }
        Integer rate = eligible == 0 ? null : (int) Math.round(100.0 * ok / eligible);
        return new Summary(rate, ok, eligible, missed);
    }

    /** Barres : jours pour la semaine, tranches de cinq jours pour le mois. */
    public static List<Bar> bars(List<HabitData> habits, String period,
                                 LocalDate from, LocalDate to, LocalDate asOf) {
        List<Bar> bars = new ArrayList<>();
        switch (period) {
            case "week" -> {
                String[] names = {"Lun", "Mar", "Mer", "Jeu", "Ven", "Sam", "Dim"};
                for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
                    bars.add(new Bar(names[day.getDayOfWeek().getValue() - 1], day, day,
                            summarize(habits, day, day, asOf)));
                }
            }
            case "month" -> {
                for (LocalDate s = from; !s.isAfter(to); s = s.plusDays(5)) {
                    LocalDate e = s.plusDays(4).isAfter(to) ? to : s.plusDays(4);
                    bars.add(new Bar(s.getDayOfMonth() + "–" + e.getDayOfMonth(), s, e,
                            summarize(habits, s, e, asOf)));
                }
            }
            default -> bars.add(new Bar("Aujourd’hui", from, to, summarize(habits, from, to, asOf)));
        }
        return bars;
    }
}