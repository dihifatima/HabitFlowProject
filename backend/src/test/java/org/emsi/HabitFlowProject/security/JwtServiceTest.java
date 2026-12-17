
package org.emsi.HabitFlowProject.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.testutil.TestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final long ACCESS_MS = 300_000L;        // 5 min
    private static final long REFRESH_MS = 604_800_000L;   // 7 jours

    private JwtService jwtService;
    private Client user;

    @BeforeEach
    void setUp() {
        jwtService = TestData.jwtService(ACCESS_MS, REFRESH_MS);
        user = TestData.client(1L, "fatima@emsi.ma");
    }

    // ---------- Access token ----------

    @Test
    void accessToken_containsSubjectTypeExtraClaimsAndAuthorities() {
        String token = jwtService.generateAccessToken(
                Map.of("fullName", "Fatima Dihi"), user);

        assertThat(jwtService.extractUsername(token))
                .isEqualTo("fatima@emsi.ma");
        assertThat(jwtService.extractTokenType(token))
                .isEqualTo("access");
        assertThat(jwtService.isAccessToken(token)).isTrue();
        assertThat(jwtService.isRefreshToken(token)).isFalse();
        String extractedFullName = jwtService.<String>extractClaim(
                token, claims -> claims.get("fullName", String.class)
        );

        assertThat(extractedFullName).isEqualTo("Fatima Dihi");

        List<?> authorities = jwtService.extractClaim(
                token, c -> c.get("authorities", List.class));

        assertThat(authorities.toArray())
                .containsExactly("CLIENT");
    }

    @Test
    void accessToken_withoutExtraClaims_isStillValid() {
        String token = jwtService.generateAccessToken(user);

        assertThat(jwtService.isAccessToken(token)).isTrue();
        assertThat(jwtService.isTokenValid(token, user)).isTrue();
    }

    @Test
    void accessToken_expiresInAboutFiveMinutes() {
        String token = jwtService.generateAccessToken(user);

        long remainingMs = jwtService.extractClaim(
                token, Claims::getExpiration).getTime()
                - System.currentTimeMillis();

        // 300 000 ms attendues, tolérance de ~2 s
        assertThat(remainingMs)
                .isBetween(ACCESS_MS - 2_000L, ACCESS_MS + 1_000L);
    }

    // ---------- Refresh token ----------

    @Test
    void refreshToken_hasRefreshTypeAndNoBusinessClaim() {
        String token = jwtService.generateRefreshToken(user);

        assertThat(jwtService.isRefreshToken(token)).isTrue();
        assertThat(jwtService.isAccessToken(token)).isFalse();
        assertThat(jwtService.extractUsername(token))
                .isEqualTo("fatima@emsi.ma");

        // Types explicites pour éviter l'ambiguïté de assertThat()
        String fullName = jwtService.extractClaim(
                token, c -> c.get("fullName", String.class));

        String jti = jwtService.extractClaim(
                token, c -> c.get("jti", String.class));

        assertThat(fullName).isNull();
        assertThat(jti).isNotBlank();
    }

    @Test
    void refreshTokens_issuedBackToBack_areAlwaysDifferent() {
        // Le jti aléatoire garantit des tokens distincts
        String first = jwtService.generateRefreshToken(user);
        String second = jwtService.generateRefreshToken(user);

        assertThat(first).isNotEqualTo(second);
        assertThat(TokenHasher.hash(first))
                .isNotEqualTo(TokenHasher.hash(second));
    }

    @Test
    void getRefreshTokenExpirationMillis_returnsConfiguredValue() {
        assertThat(jwtService.getRefreshTokenExpirationMillis())
                .isEqualTo(REFRESH_MS);
    }

    // ---------- Validation ----------

    @Test
    void isTokenValid_trueForSameUser_falseForAnotherUser() {
        String token = jwtService.generateAccessToken(user);
        Client other = TestData.client(2L, "someone.else@emsi.ma");

        assertThat(jwtService.isTokenValid(token, user)).isTrue();
        assertThat(jwtService.isTokenValid(token, other)).isFalse();
    }

    @Test
    void expiredToken_isRejected() {
        JwtService shortLived = TestData.jwtService(-1_000L, REFRESH_MS);
        String token = shortLived.generateAccessToken(user);

        assertThatThrownBy(() -> shortLived.extractUsername(token))
                .isInstanceOf(ExpiredJwtException.class);

        assertThatThrownBy(() -> shortLived.isTokenValid(token, user))
                .isInstanceOf(ExpiredJwtException.class);
    }

    @Test
    void tokenSignedWithAnotherKey_isRejected() {
        JwtService attacker = TestData.jwtService(
                TestData.OTHER_SECRET_B64, ACCESS_MS, REFRESH_MS);

        String forged = attacker.generateAccessToken(user);

        assertThatThrownBy(() -> jwtService.extractUsername(forged))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void unsignedToken_isRejected() {
        // Attaque classique "alg=none"
        String unsigned = Jwts.builder()
                .setSubject("fatima@emsi.ma")
                .claim("type", "access")
                .compact();

        assertThatThrownBy(() -> jwtService.extractUsername(unsigned))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void malformedToken_isRejected() {
        assertThatThrownBy(() -> jwtService.extractUsername("not-a-jwt"))
                .isInstanceOf(JwtException.class);

        assertThatThrownBy(() -> jwtService.isRefreshToken("a.b.c"))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void tamperedPayload_isRejected() {
        String token = jwtService.generateAccessToken(user);
        String[] parts = token.split("\\.");

        // Remplacement de la charge utile par celle d'un autre token
        String otherPayload = jwtService.generateAccessToken(
                TestData.client(9L, "admin@emsi.ma")).split("\\.")[1];

        String tampered = parts[0] + "." + otherPayload + "." + parts[2];

        assertThatThrownBy(() -> jwtService.extractUsername(tampered))
                .isInstanceOf(JwtException.class);
    }
}
