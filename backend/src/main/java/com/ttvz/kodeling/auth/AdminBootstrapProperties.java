package com.ttvz.kodeling.auth;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
class AdminBootstrapProperties {

    private static final String PLACEHOLDER_PASSWORD = "change-me-now";
    private static final int MIN_PASSWORD_LENGTH = 12;

    private final List<String> emails;
    private final String password;

    AdminBootstrapProperties(Environment environment) {
        this.emails = Arrays.stream(
                environment.getProperty("ADMIN_BOOTSTRAP_EMAILS", "").split(",")
            )
            .map(String::trim)
            .filter(StringUtils::hasText)
            .map(email -> email.toLowerCase(Locale.ROOT))
            .distinct()
            .toList();

        this.password = environment.getProperty(
            "ADMIN_BOOTSTRAP_PASSWORD", ""
        );
    }

    boolean isEnabled() {
        return !emails.isEmpty();
    }

    List<String> getEmails() {
        return emails;
    }

    String getPassword() {
        return password;
    }

    void validate(boolean emulator) {
        if (!isEnabled()) {
            return;
        }

        if (!StringUtils.hasText(password)
            || password.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalStateException(
                "Admin bootstrap password must contain at least 12 characters"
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
