package org.emsi.HabitFlowProject.progress;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class BadgeService {

    public record BadgeView(String code, String label, String description, int threshold, LocalDate awardedOn) {}

    private final JdbcTemplate jdbc;

    public List<BadgeView> catalogue(long userId) {
        return jdbc.query(
                "SELECT b.code, b.label, b.description, b.threshold, u.awarded_on FROM badge b "
                        + "LEFT JOIN user_badge u ON u.badge_code = b.code AND u.user_id = ? "
                        + "ORDER BY b.threshold",
                (rs, i) -> new BadgeView(rs.getString("code"), rs.getString("label"),
                        rs.getString("description"), rs.getInt("threshold"),
                        rs.getObject("awarded_on", LocalDate.class)),
                userId);
    }

    /** Attribue les badges dont le seuil est atteint ; renvoie uniquement les nouveaux (jamais de doublon). */
    @Transactional
    public List<BadgeView> award(long userId, int bestStreak, LocalDate today) {
        List<BadgeView> fresh = new ArrayList<>();
        for (BadgeView b : catalogue(userId)) {
            if (b.awardedOn() == null && bestStreak >= b.threshold()) {
                int inserted = jdbc.update(
                        "INSERT INTO user_badge (user_id, badge_code, awarded_on) VALUES (?, ?, ?) "
                                + "ON CONFLICT DO NOTHING",
                        userId, b.code(), java.sql.Date.valueOf(today));
                if (inserted == 1) {
                    fresh.add(new BadgeView(b.code(), b.label(), b.description(), b.threshold(), today));
                }
            }
        }
        return fresh;
    }
}