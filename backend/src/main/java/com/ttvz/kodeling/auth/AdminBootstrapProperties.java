package com.ttvz.kodeling.auth;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class AdminBootstrapProperties {

    private static final String PLACEHOLDER_PASSWORD = "change-me-now";
    private static final int MIN_PASSWORD_LENGTH = 12;
    /** The minimum that Firebase itself accepts. */
    private static final int MIN_EMULATOR_PASSWORD_LENGTH = 6;

    private final List<String> emails;
    private final String password;

    AdminBootstrapProperties(Environment environment) {
        this.emails = Arrays.stream(
                environment.getProperty("ADMIN_BOOTSTRAP_EMAILS", "").split(",")
            )
            .map(AdminBootstrapProperties::normalizeEmail)
            .filter(StringUtils::hasText)
            .distinct()
            .toList();

        this.password = environment.getProperty(
            "ADMIN_BOOTSTRAP_PASSWORD", ""
        );
    }

    boolean isEnabled() {
        return !emails.isEmpty();
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    public boolean isBootstrapEmail(String email) {
        return emails.contains(normalizeEmail(email));
    }

    List<String> getEmails() {
        return emails;
    }

    String getPassword() {
        return password;
    }

    static int minPasswordLength(boolean emulator) {
        return emulator ? MIN_EMULATOR_PASSWORD_LENGTH : MIN_PASSWORD_LENGTH;
    }

    void validate(boolean emulator) {
        if (!isEnabled()) {
            return;
        }

        if (!StringUtils.hasText(password)
            || password.length() < minPasswordLength(emulator)) {
            throw new IllegalStateException(
                "Admin bootstrap password must contain at least "
                    + minPasswordLength(emulator) + " characters"
            );
        }

        if (!emulator && PLACEHOLDER_PASSWORD.equals(password)) {
            throw new IllegalStateException(
                "Admin bootstrap placeholder password is not allowed in production"
            );
        }
    }

    boolean isBootstrapPassword(String candidate) {
        return PLACEHOLDER_PASSWORD.equals(candidate)
            || password.equals(candidate);
    }
}
