package com.ttvz.kodeling.users;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Serializes changes to admin membership and account status, including bootstrap. */
@Component
public class AdminUserLock {
    private final JdbcTemplate jdbc;

    public AdminUserLock(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void acquire() {
        jdbc.execute("SELECT pg_advisory_xact_lock(260026)");
    }
}
