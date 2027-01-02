package com.ttvz.kodeling.users;

import com.ttvz.kodeling.auth.AdminBootstrapProperties;
import com.ttvz.kodeling.common.exception.ConflictException;
import com.ttvz.kodeling.common.exception.ResourceNotFoundException;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
class AdminUserStatusService {
    private final AdminUserLock adminLock;
    private final JdbcClient jdbc;
    private final AdminBootstrapProperties bootstrap;

    AdminUserStatusService(AdminUserLock adminLock, JdbcClient jdbc, AdminBootstrapProperties bootstrap) {
        this.adminLock = adminLock;
        this.jdbc = jdbc;
        this.bootstrap = bootstrap;
    }

    void block(UUID actor, UUID target, String reason) {
        Target account = lockForChange(actor, target);
        if (actor.equals(target)) {
            throw new ConflictException("An administrator cannot block their own account");
        }
        if (isBootstrapAdmin(account)) {
            throw new ConflictException("A bootstrap administrator cannot be blocked");
        }
        if (account.status() == UserStatus.BLOCKED) {
            return;
        }
        requireAnotherAdminIfActive(target, account);
        jdbc.sql("""
            UPDATE users SET status = 'BLOCKED', blocked_reason = :reason,
                blocked_by = :actor, blocked_at = clock_timestamp() WHERE id = :id
            """).param("reason", reason).param("actor", actor).param("id", target).update();
    }

    void unblock(UUID actor, UUID target) {
        if (lockForChange(actor, target).status() == UserStatus.BLOCKED) {
            jdbc.sql("""
                UPDATE users SET status = 'ACTIVE', blocked_reason = NULL, blocked_note = NULL,
                    blocked_by = NULL, blocked_at = NULL WHERE id = :id
                """).param("id", target).update();
        }
    }

    void updateRole(UUID actor, UUID target, UserRole role) {
        Target account = lockForChange(actor, target);
        if (account.role() == role) {
            return;
        }
        if (role == UserRole.USER) {
            if (isBootstrapAdmin(account)) {
                throw new ConflictException("A bootstrap administrator cannot be demoted");
            }
            requireAnotherAdminIfActive(target, account);
        }
        jdbc.sql("UPDATE users SET role = :role WHERE id = :id")
            .param("role", role.name()).param("id", target).update();
    }

    private boolean isBootstrapAdmin(Target account) {
        return account.role() == UserRole.ADMIN && bootstrap.isBootstrapEmail(account.email());
    }

    private void requireAnotherAdminIfActive(UUID target, Target account) {
        if (account.role() == UserRole.ADMIN && account.status() == UserStatus.ACTIVE
            && !jdbc.sql("SELECT EXISTS (SELECT 1 FROM users WHERE role = 'ADMIN' AND status = 'ACTIVE' AND id <> :id)")
                .param("id", target).query(Boolean.class).single()) {
            throw new ConflictException("At least one active administrator is required");
        }
    }

    private record Target(UserRole role, UserStatus status, String email) {
    }

    private Target lockForChange(UUID actor, UUID target) {
        adminLock.acquire();
        boolean allowed = jdbc.sql("""
            SELECT role = 'ADMIN' AND status = 'ACTIVE' AND NOT must_change_password
            FROM users WHERE id = :id FOR NO KEY UPDATE
            """).param("id", actor).query(Boolean.class).optional().orElse(false);
        if (!allowed) {
            throw new AccessDeniedException("Access denied");
        }
        return jdbc.sql("SELECT role, status, email FROM users WHERE id = :id FOR NO KEY UPDATE")
            .param("id", target).query((row, index) -> new Target(UserRole.valueOf(row.getString("role")),
                UserStatus.valueOf(row.getString("status")), row.getString("email"))).optional()
            .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
