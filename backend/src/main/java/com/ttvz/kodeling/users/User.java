package com.ttvz.kodeling.users;

import com.ttvz.kodeling.common.id.GeneratedUuidV7;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "users")
public class User {
    @Id
    @GeneratedUuidV7
    private UUID id;

    @Column(name = "auth_subject", nullable = false, unique = true)
    private String authSubject;

    @Column(nullable = false)
    private String email;

    @Column(name = "email_verified", nullable = false, updatable = false)
    private boolean emailVerified;

    @Column(name = "display_name", nullable = false)
    private String displayName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private UserRole role = UserRole.USER;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private UserStatus status = UserStatus.ACTIVE;

    @Column(name = "blocked_reason")
    private String blockedReason;

    @Column(name = "blocked_note")
    private String blockedNote;

    @Column(name = "blocked_by")
    private UUID blockedBy;

    @Column(name = "blocked_at")
    private Instant blockedAt;

    @Column(name = "must_change_password", nullable = false)
    private boolean mustChangePassword = false;

    @Column(name = "time_zone", nullable = false)
    private String timeZone = "UTC";

    @Column(name = "time_zone_changed_at")
    private Instant timeZoneChangedAt;

    @Column(nullable = false)
    private int xp = 0;

    @Column(nullable = false)
    private int level = 1;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "auth_not_before")
    private Instant authNotBefore;

    protected User() {
    }

    public User(String authSubject, String email, String displayName, Instant createdAt) {
        this.authSubject = authSubject;
        this.email = email;
        this.displayName = displayName;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public String getAuthSubject() {
        return authSubject;
    }

    public String getEmail() {
        return email;
    }

    public boolean hasEmail(String tokenEmail) {
        return email.equalsIgnoreCase(tokenEmail);
    }

    public boolean isEmailVerified() {
        return emailVerified;
    }

    public String getDisplayName() {
        return displayName;
    }

    public UserRole getRole() {
        return role;
    }

    public UserStatus getStatus() {
        return status;
    }

    public String getBlockedReason() {
        return blockedReason;
    }

    public String getBlockedNote() {
        return blockedNote;
    }

    public UUID getBlockedBy() {
        return blockedBy;
    }

    public Instant getBlockedAt() {
        return blockedAt;
    }

    public boolean isMustChangePassword() {
        return mustChangePassword;
    }

    public String getTimeZone() {
        return timeZone;
    }

    public Instant getTimeZoneChangedAt() {
        return timeZoneChangedAt;
    }

    public int getXp() {
        return xp;
    }

    public int getLevel() {
        return level;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getAuthNotBefore() {
        return authNotBefore;
    }

    public void changeTimeZone(String timeZone, Instant changedAt) {
        this.timeZone = timeZone;
        this.timeZoneChangedAt = changedAt;
    }

    public void markForAdminBootstrap(Instant authNotBefore) {
        if (status != UserStatus.ACTIVE) {
            throw new IllegalStateException(
                "Inactive user cannot be bootstrapped"
            );
        }

        if (role == UserRole.ADMIN && !mustChangePassword) {
            throw new IllegalStateException(
                "Administrator has already completed bootstrap"
            );
        }

        this.authNotBefore = Objects.requireNonNull(authNotBefore);
        this.role = UserRole.ADMIN;
        this.mustChangePassword = true;
    }

    public void completeInitialPasswordChange(Instant authNotBefore) {
        if (status != UserStatus.ACTIVE
            || role != UserRole.ADMIN
            || !mustChangePassword) {

            throw new IllegalStateException(
                "User cannot complete initial password change"
            );
        }

        Objects.requireNonNull(authNotBefore);

        if (this.authNotBefore != null
            && !authNotBefore.isAfter(this.authNotBefore)) {
            throw new IllegalStateException(
                "Invalid authentication timestamp"
            );
        }

        this.authNotBefore = authNotBefore;
        this.mustChangePassword = false;
    }
}
