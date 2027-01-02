package com.ttvz.kodeling.users;

import com.ttvz.kodeling.common.exception.BadRequestException;
import com.ttvz.kodeling.common.exception.ResourceNotFoundException;
import com.ttvz.kodeling.gamification.Rank;
import com.ttvz.kodeling.gamification.StreakRules;
import com.ttvz.kodeling.settings.SettingsReader;
import com.ttvz.kodeling.users.dto.AdminUser;
import com.ttvz.kodeling.users.dto.AdminUserPage;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
class AdminUserReadRepository {
    private static final String PROFILE = """
        SELECT u.id, u.display_name, u.email, u.email_verified, u.role, u.status, u.xp, u.time_zone,
               statement_timestamp() AS now, st.current_streak, st.last_active_day, st.freezes_available,
               (SELECT count(DISTINCT s.problem_id) FROM submissions s
                WHERE s.user_id = u.id AND s.status = 'ACCEPTED') AS solved_count
        FROM users u LEFT JOIN user_streaks st ON st.user_id = u.id
        """;
    private static final String FILTER = """
        WHERE (:status = '' OR u.status = :status)
          AND (strpos(lower(u.display_name), lower(:search)) > 0 OR strpos(lower(u.email), lower(:search)) > 0)
        """;

    private final JdbcClient jdbc;
    private final SettingsReader settings;

    AdminUserReadRepository(JdbcClient jdbc, SettingsReader settings) {
        this.jdbc = jdbc;
        this.settings = settings;
    }

    AdminUserPage list(String search, UserStatus status, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new BadRequestException("page must be nonnegative and size must be between 1 and 100");
        }
        if (search.indexOf('\0') >= 0) {
            throw new BadRequestException("Invalid search text");
        }
        String term = search.strip();
        String state = status == null ? "" : status.name();
        long total = jdbc.sql("SELECT count(*) FROM users u " + FILTER)
            .param("search", term).param("status", state).query(Long.class).single();
        var items = jdbc.sql(PROFILE + FILTER + " ORDER BY lower(u.display_name), u.id LIMIT :size OFFSET :offset")
            .param("search", term).param("status", state).param("size", size).param("offset", (long) page * size)
            .query(profileMapper(settings.rankThresholds())).list();
        return new AdminUserPage(items, page, size, total, Math.ceilDiv(total, size));
    }

    AdminUser get(UUID id) {
        return jdbc.sql(PROFILE + " WHERE u.id = :id").param("id", id)
            .query(profileMapper(settings.rankThresholds())).optional()
            .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private static RowMapper<AdminUser> profileMapper(List<Integer> thresholds) {
        return (row, index) -> {
            int xp = row.getInt("xp");
            ZoneId zone = ZoneId.of(row.getString("time_zone"));
            LocalDate today = LocalDate.ofInstant(row.getTimestamp("now").toInstant(), zone);
            LocalDate lastDay = row.getObject("last_active_day", LocalDate.class);
            int streak = StreakRules.current(row.getInt("current_streak"), lastDay, row.getInt("freezes_available") > 0,
                today);
            return new AdminUser(row.getObject("id", UUID.class), row.getString("display_name"), row.getString("email"),
                row.getBoolean("email_verified"), UserRole.valueOf(row.getString("role")),
                UserStatus.valueOf(row.getString("status")), Rank.level(xp, thresholds), xp, streak,
                row.getLong("solved_count"));
        };
    }
}
