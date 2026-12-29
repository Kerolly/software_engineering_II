package com.ttvz.kodeling.auth;

import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.AuthErrorCode;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.UserRecord;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

@Service
class FirebaseAdminService {

    private final ObjectProvider<FirebaseApp> firebaseAppProvider;

    FirebaseAdminService(ObjectProvider<FirebaseApp> firebaseAppProvider) {
        this.firebaseAppProvider = firebaseAppProvider;
    }

    private FirebaseAuth firebaseAuth() {
        return FirebaseAuth.getInstance(firebaseAppProvider.getObject());
    }

    Optional<UserRecord> findByEmail(String email)
        throws FirebaseAuthException {

        try {
            return Optional.of(firebaseAuth().getUserByEmail(email));
        } catch (FirebaseAuthException ex) {
            if (ex.getAuthErrorCode() == AuthErrorCode.USER_NOT_FOUND) {
                return Optional.empty();
            }

            throw ex;
        }
    }

    UserRecord createUser(
        String email,
        String password,
        String displayName
    ) throws FirebaseAuthException {

        UserRecord.CreateRequest request = new UserRecord.CreateRequest()
            .setEmail(email)
            .setPassword(password)
            .setDisplayName(displayName);

        return firebaseAuth().createUser(request);
    }

    void deleteUser(String uid) throws FirebaseAuthException {
        firebaseAuth().deleteUser(uid);
    }

    void changePasswordAndRevoke(String uid, String password)
        throws FirebaseAuthException {

        FirebaseAuth auth = firebaseAuth();

        UserRecord.UpdateRequest request = new UserRecord.UpdateRequest(uid)
            .setPassword(password);

        auth.updateUser(request);
        auth.revokeRefreshTokens(uid);
    }

    String verifyNonRevokedToken(String token)
        throws FirebaseAuthException {

        return firebaseAuth()
            .verifyIdToken(token, true)
            .getUid();
    }
}
