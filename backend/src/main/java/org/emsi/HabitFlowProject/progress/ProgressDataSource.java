package org.emsi.HabitFlowProject.progress;

import lombok.RequiredArgsConstructor;
import org.emsi.HabitFlowProject.progress.engine.ProgressEngine.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Repository
@RequiredArgsConstructor
public class ProgressDataSource {

    // A ADAPTER au V4 de l'équipe si les noms de tables ou de colonnes diffèrent.
    private static final String HABITS =
            "SELECT id::text AS id, title, unit, frequency, start_date, archived_on "
                    + "FROM habit WHERE owner_id = ? ORDER BY title";
    private static final String GOALS =
            "SELECT g.habit_id::text AS habit_id, g.target, g.valid_from, g.valid_until "
                    + "FROM habit_goal g JOIN habit h ON h.id = g.habit_id WHERE h.owner_id = ?";
    private static final String RECORDS =
            "SELECT r.habit_id::text AS habit_id, r.record_date, r.quantity "
                    + "FROM habit_record r JOIN habit h ON h.id = r.habit_id WHERE h.owner_id = ?";
    private static final String HISTORY_FROM =
            " FROM habit_record r JOIN habit h ON h.id = r.habit_id WHERE h.owner_id = ?";

    private final JdbcTemplate jdbc;

    public List<HabitData> loadHabits(long userId) {
        Map<String, List<Goal>> goals = new HashMap<>();
        jdbc.query(GOALS, (RowCallbackHandler) rs -> goals
                .computeIfAbsent(rs.getString("habit_id"), k -> new ArrayList<>())
                .add(new Goal(rs.getBigDecimal("target"),
                        rs.getObject("valid_from", LocalDate.class),
                        rs.getObject("valid_until", LocalDate.class))), userId);

        Map<String, List<Entry>> records = new HashMap<>();
        jdbc.query(RECORDS, (RowCallbackHandler) rs -> records
                .computeIfAbsent(rs.getString("habit_id"), k -> new ArrayList<>())
                .add(new Entry(rs.getObject("record_date", LocalDate.class),
                        rs.getBigDecimal("quantity"))), userId);

        return jdbc.query(HABITS, (rs, i) -> {
            Habit habit = new Habit(rs.getString("id"), rs.getString("title"), rs.getString("unit"),
                    Frequency.of(rs.getString("frequency")),
                    rs.getObject("start_date", LocalDate.class),
                    rs.getObject("archived_on", LocalDate.class));
            return new HabitData(habit,
                    goals.getOrDefault(habit.id(), List.of()),
                    records.getOrDefault(habit.id(), List.of()));
        }, userId);
    }

    public record HistoryRow(String id, String habitId, String habitTitle, String unit,
                             LocalDate date, BigDecimal quantity) {}

    public record HistoryPage(List<HistoryRow> rows, long total) {}

    public HistoryPage history(long userId, String habitId, LocalDate from, LocalDate to, int page, int size) {
        StringBuilder where = new StringBuilder(HISTORY_FROM);
        List<Object> args = new ArrayList<>(List.of(userId));
        if (habitId != null) {
            where.append(" AND r.habit_id::text = ?");
            args.add(habitId);
        }
        if (from != null) {
            where.append(" AND r.record_date >= ?");
            args.add(java.sql.Date.valueOf(from));
        }
        if (to != null) {
            where.append(" AND r.record_date <= ?");
            args.add(java.sql.Date.valueOf(to));
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*)" + where, Long.class, args.toArray());

        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(size);
        pageArgs.add((long) page * size);
        List<HistoryRow> rows = jdbc.query(
                "SELECT r.id::text AS id, r.habit_id::text AS habit_id, h.title, h.unit, "
                        + "r.record_date, r.quantity" + where
                        + " ORDER BY r.record_date DESC, r.id DESC LIMIT ? OFFSET ?",
                (rs, i) -> new HistoryRow(rs.getString("id"), rs.getString("habit_id"),
                        rs.getString("title"), rs.getString("unit"),
                        rs.getObject("record_date", LocalDate.class), rs.getBigDecimal("quantity")),
                pageArgs.toArray());
        return new HistoryPage(rows, total == null ? 0 : total);
    }
}