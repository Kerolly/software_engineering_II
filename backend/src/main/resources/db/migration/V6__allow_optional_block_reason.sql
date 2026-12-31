ALTER TABLE users DROP CONSTRAINT chk_users_blocking,
    ADD CONSTRAINT chk_users_blocking CHECK (
        (status = 'BLOCKED'
            AND (blocked_reason IS NULL OR (
                char_length(trim(blocked_reason)) BETWEEN 1 AND 500
                AND blocked_reason ~ '[^[:space:]]'
            ))
            AND blocked_by IS NOT NULL AND blocked_at IS NOT NULL)
        OR
        (status = 'ACTIVE' AND blocked_reason IS NULL AND blocked_note IS NULL
            AND blocked_by IS NULL AND blocked_at IS NULL)
    );
