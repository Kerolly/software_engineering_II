package com.ttvz.kodeling.auth;

import com.nimbusds.jwt.PlainJWT;
import java.text.ParseException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.MappedJwtClaimSetConverter;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.util.StringUtils;

final class FirebaseTokens {
    static final String GOOGLE_JWKS =
        "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";
    private static final String INVALID = "Invalid Firebase ID token";
    /** How far Google's clock may be ahead of ours. Only for the times of issue: the expiry stays strict. */
    private static final Duration CLOCK_DIFFERENCE = Duration.ofSeconds(30);
    private static final MappedJwtClaimSetConverter CLAIMS = MappedJwtClaimSetConverter.withDefaults(Map.of());

    private FirebaseTokens() {
    }

    static JwtDecoder production(String project, Clock clock, String keySetUri) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(keySetUri)
            .jwsAlgorithm(SignatureAlgorithm.RS256).build();
        decoder.setClaimSetConverter(FirebaseTokens::convert);
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(validators(project, clock),
            jwt -> result(jwt.getHeaders().get("kid") instanceof String kid && StringUtils.hasText(kid))));
        return decoder;
    }

    static JwtDecoder emulator(String project, Clock clock) {
        OAuth2TokenValidator<Jwt> validator = validators(project, clock);
        return token -> {
            try {
                PlainJWT plain = PlainJWT.parse(token);
                if (!token.endsWith(".")) {
                    throw new BadJwtException(INVALID);
                }
                Map<String, Object> converted = convert(plain.getJWTClaimsSet().getClaims());
                Jwt jwt = Jwt.withTokenValue(token)
                    .headers(headers -> headers.putAll(plain.getHeader().toJSONObject()))
                    .claims(claims -> claims.putAll(converted)).build();
                if (validator.validate(jwt).hasErrors()) {
                    throw new BadJwtException(INVALID);
                }
                return jwt;
            } catch (ParseException | IllegalArgumentException ex) {
                throw new BadJwtException(INVALID);
            }
        };
    }

    private static Map<String, Object> convert(Map<String, Object> claims) {
        // Check before Spring maps registered claims and can supply a missing issued-at value.
        for (String name : List.of("exp", "iat", "auth_time", "iss", "aud", "sub")) {
            if (claims.get(name) == null) {
                throw new BadJwtException(INVALID);
            }
        }
        return CLAIMS.convert(claims);
    }

    private static OAuth2TokenValidator<Jwt> validators(String project, Clock clock) {
        JwtTimestampValidator timestamps = new JwtTimestampValidator(Duration.ZERO);
        timestamps.setClock(clock);
        return new DelegatingOAuth2TokenValidator<>(new JwtIssuerValidator("https://securetoken.google.com/" + project),
            timestamps, jwt -> {
                Instant now = clock.instant();
                Instant latestIssue = now.plus(CLOCK_DIFFERENCE);
                Object authTime = jwt.getClaims().get("auth_time");
                return result(List.of(project).equals(jwt.getAudience()) && StringUtils.hasText(jwt.getSubject())
                    && jwt.getExpiresAt().isAfter(now) && !jwt.getIssuedAt().isAfter(latestIssue)
                    && (authTime instanceof Long || authTime instanceof Integer)
                    && ((Number) authTime).longValue() <= latestIssue.getEpochSecond());
            });
    }

    private static OAuth2TokenValidatorResult result(boolean valid) {
        return valid ? OAuth2TokenValidatorResult.success()
            : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
    }
}
