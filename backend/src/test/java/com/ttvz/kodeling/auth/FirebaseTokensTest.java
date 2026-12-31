package com.ttvz.kodeling.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

class FirebaseTokensTest {
    private static final Instant NOW = Instant.parse("2030-01-01T00:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String PROJECT = "demo-kodeling";
    private static RSAKey key;
    private static JwtDecoder decoder;
    private static HttpServer server;

    @BeforeAll
    static void startKeyServer() throws Exception {
        key = new RSAKeyGenerator(2048).keyID("test").generate();
        byte[] body = new JWKSet(key.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/keys", exchange -> {
            try (exchange) {
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        server.start();
        decoder = FirebaseTokens.production(PROJECT, CLOCK, "http://127.0.0.1:" + server.getAddress().getPort()
            + "/keys");
    }

    @AfterAll
    static void stopKeyServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    private static JWTClaimsSet claims() {
        return new JWTClaimsSet.Builder().subject("user").issuer("https://securetoken.google.com/" + PROJECT)
            .audience(PROJECT).issueTime(Date.from(NOW)).expirationTime(Date.from(NOW.plusSeconds(60)))
            .claim("auth_time", NOW.getEpochSecond()).build();
    }

    private static String sign(JWTClaimsSet claims, RSAKey signingKey, JWSAlgorithm alg, String kid) throws Exception {
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(alg).keyID(kid).build(), claims);
        jwt.sign(new RSASSASigner(signingKey));
        return jwt.serialize();
    }

    @Test
    void acceptsTrustedSignatureAndRejectsAnotherKey() throws Exception {
        assertThat(decoder.decode(sign(claims(), key, JWSAlgorithm.RS256, "test")).getSubject()).isEqualTo("user");
        String invalid = sign(claims(), new RSAKeyGenerator(2048).generate(), JWSAlgorithm.RS256, "test");
        assertThatThrownBy(() -> decoder.decode(invalid)).isInstanceOf(JwtException.class);
    }

    @Test
    void rejectsUnsupportedAlgorithmAndMissingOrUnknownKeyId() throws Exception {
        for (String token : new String[] { sign(claims(), key, JWSAlgorithm.RS512, "test"),
                sign(claims(), key, JWSAlgorithm.RS256, null), sign(claims(), key, JWSAlgorithm.RS256, "unknown") }) {
            assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"exp", "iat", "auth_time", "iss", "aud", "sub"})
    void requiresEachClaim(String missing) throws Exception {
        JWTClaimsSet incomplete = new JWTClaimsSet.Builder(claims()).claim(missing, null).build();
        assertRejectedInBothModes(incomplete);
    }

    @Test
    void enforcesTimeProjectAndSubject() throws Exception {
        for (var entry : Map.of("exp", Date.from(NOW), "iat", Date.from(NOW.plusSeconds(31)),
                "auth_time", NOW.plusSeconds(31).getEpochSecond(), "aud", "other", "iss", "https://example.test",
                "sub", "  ").entrySet()) {
            assertRejectedInBothModes(new JWTClaimsSet.Builder(claims()).claim(entry.getKey(), entry.getValue())
                .build());
        }
        assertRejectedInBothModes(new JWTClaimsSet.Builder(claims()).expirationTime(Date.from(NOW.minusSeconds(1)))
            .build());
    }

    @Test
    void acceptsATokenIssuedAFewSecondsAheadOfOurClock() throws Exception {
        JWTClaimsSet ahead = new JWTClaimsSet.Builder(claims()).issueTime(Date.from(NOW.plusSeconds(30)))
            .claim("auth_time", NOW.plusSeconds(30).getEpochSecond()).build();
        assertThat(decoder.decode(sign(ahead, key, JWSAlgorithm.RS256, "test")).getSubject()).isEqualTo("user");
        assertThat(FirebaseTokens.emulator(PROJECT, CLOCK).decode(new PlainJWT(ahead).serialize()).getSubject())
            .isEqualTo("user");
    }

    private static void assertRejectedInBothModes(JWTClaimsSet invalid) throws Exception {
        String signed = sign(invalid, key, JWSAlgorithm.RS256, "test");
        assertThatThrownBy(() -> decoder.decode(signed)).isInstanceOf(JwtException.class);
        String unsigned = new PlainJWT(invalid).serialize();
        assertThatThrownBy(() -> FirebaseTokens.emulator(PROJECT, CLOCK).decode(unsigned))
            .isInstanceOf(JwtException.class);
    }

    @Test
    void unsignedTokensRequireEmulatorMode() {
        String token = new PlainJWT(claims()).serialize();
        assertThat(FirebaseTokens.emulator(PROJECT, CLOCK).decode(token).getSubject()).isEqualTo("user");
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void rejectsEmulatorInDefaultProductionAndMixedProfiles() {
        MockEnvironment env = new MockEnvironment()
            .withProperty("FIREBASE_PROJECT_ID", PROJECT)
            .withProperty("FIREBASE_AUTH_EMULATOR_HOST", "127.0.0.1:9099")
            .withProperty("server.address", "127.0.0.1");

        for (String[] profiles : new String[][] {
            {}, {"production"}, {"prod", "local"} }) {
            env.setActiveProfiles(profiles);

            assertThatThrownBy(() -> new FirebaseConfiguration(env))
                .isInstanceOf(IllegalStateException.class);
        }

        env.setActiveProfiles("local");

        assertThat(new FirebaseConfiguration(env).firebaseJwtDecoder(CLOCK))
            .isNotNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.0.0.0", "192.168.1.10", ""})
    void rejectsEmulatorWithoutLoopbackBinding(String address) {
        MockEnvironment env = new MockEnvironment()
            .withProperty("FIREBASE_PROJECT_ID", PROJECT)
            .withProperty("FIREBASE_AUTH_EMULATOR_HOST", "127.0.0.1:9099")
            .withProperty("server.address", address);

        env.setActiveProfiles("local");

        assertThatThrownBy(() -> new FirebaseConfiguration(env))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("127.0.0.1");
    }
}
