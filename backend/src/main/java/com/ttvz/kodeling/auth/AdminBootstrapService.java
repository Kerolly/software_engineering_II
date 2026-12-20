package com.ttvz.kodeling.auth;

import com.google.firebase.auth.FirebaseAuthException;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

@Service
@Profile("!test")
class AdminBootstrapService implements ApplicationRunner {
    private final AdminBootstrapProperties properties;
    private final FirebaseConfiguration firebaseConfiguration;
    private final FirebaseEmulatorReadiness readiness;
    private final AdminAccountBootstrap accounts;

    AdminBootstrapService(AdminBootstrapProperties properties, FirebaseConfiguration firebaseConfiguration,
                          FirebaseEmulatorReadiness readiness, AdminAccountBootstrap accounts) {
        this.properties = properties;
        this.firebaseConfiguration = firebaseConfiguration;
        this.readiness = readiness;
        this.accounts = accounts;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!properties.isEnabled()) {
            return;
        }

        boolean emulator = firebaseConfiguration.isEmulator();
        properties.validate(emulator);
        if (emulator) {
            readiness.awaitReady();
        }

        try {
            for (String email : properties.getEmails()) {
                accounts.bootstrapAdmin(email);
            }
        } catch (FirebaseAuthException ex) {
            throw new IllegalStateException("Firebase admin bootstrap failed: " + ex.getAuthErrorCode());
        }
    }
}
