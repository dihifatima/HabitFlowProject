package org.emsi.HabitFlowProject.auth.local;

import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.exception.InvalidTokenException;
import org.emsi.HabitFlowProject.exception.TokenAlreadyUsedException;
import org.emsi.HabitFlowProject.exception.TokenExpiredException;
import org.emsi.HabitFlowProject.security.JwtService;
import org.emsi.HabitFlowProject.security.TokenHasher;
import org.emsi.HabitFlowProject.testutil.TestData;
import org.emsi.HabitFlowProject.user.RefreshToken;
import org.emsi.HabitFlowProject.user.RefreshTokenRepository;
import org.emsi.HabitFlowProject.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Utilise un vrai JwtService (pas de mock) pour tester la rotation des refresh tokens
 * avec de vrais JWT ; seuls les repositories sont simulés.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuthTokenServiceTest {

    private static final long ACCESS_MS = 300_000L;
    private static final long REFRESH_MS = 604_800_000L;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;
    @Mock
    private UserRepository userRepository;

    private JwtService jwtService;
    private AuthTokenService service;
    private Client user;

    @BeforeEach
    void setUp() {
        jwtService = TestData.jwtService(ACCESS_MS, REFRESH_MS);
        service = new AuthTokenService(jwtService, refreshTokenRepository, userRepository);
        user = TestData.client(1L, "fatima@emsi.ma");

        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userRepository.findByEmail("fatima@emsi.ma")).thenReturn(Optional.of(user));
    }

    /** Émet un couple de tokens et renvoie la ligne RefreshToken qui aurait été écrite en base. */
    private RefreshToken storedTokenFor(AuthenticationResponse issued) {
        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(captor.capture());
        RefreshToken stored = captor.getValue();
        when(refreshTokenRepository.findByTokenHash(TokenHasher.hash(issued.refreshToken())))
                .thenReturn(Optional.of(stored));
        return stored;
    }

    // ---------- issueTokens ----------

    @Test
    void issueTokens_returnsBothTokensRolesAndFullName() {
        AuthenticationResponse response = service.issueTokens(user);

        assertThat(jwtService.isAccessToken(response.accessToken())).isTrue();
        assertThat(jwtService.isRefreshToken(response.refreshToken())).isTrue();
        assertThat(response.roles()).containsExactly("CLIENT");
        assertThat(response.fullName()).isEqualTo("Fatima Dihi");
    }

    @Test
    void issueTokens_storesOnlyTheHashOfTheRefreshToken() {
        LocalDateTime before = LocalDateTime.now();

        AuthenticationResponse response = service.issueTokens(user);

        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(captor.capture());
        RefreshToken stored = captor.getValue();

        assertThat(stored.getTokenHash()).isEqualTo(TokenHasher.hash(response.refreshToken()));
        assertThat(stored.getTokenHash()).isNotEqualTo(response.refreshToken());
        assertThat(stored.isRevoked()).isFalse();
        assertThat(stored.getUser()).isSameAs(user);
        // expire dans ~7 jours
        assertThat(stored.getExpiresAt()).isAfter(before.plusDays(7).minusMinutes(1));
        assertThat(stored.getExpiresAt()).isBefore(LocalDateTime.now().plusDays(7).plusMinutes(1));
    }

    // ---------- refresh ----------

    @Test
    void refresh_validToken_rotatesAndRevokesOldOne() {
        AuthenticationResponse first = service.issueTokens(user);
        RefreshToken stored = storedTokenFor(first);

        AuthenticationResponse second = service.refresh(new RefreshTokenRequest(first.refreshToken()));

        assertThat(stored.isRevoked()).isTrue();                       // l'ancien est consommé
        assertThat(second.refreshToken()).isNotEqualTo(first.refreshToken());
        assertThat(jwtService.isRefreshToken(second.refreshToken())).isTrue();
        // 1 émission initiale + 1 sauvegarde de l'ancien (révoqué) + 1 nouveau token
        verify(refreshTokenRepository, times(3)).save(any(RefreshToken.class));
    }

    @Test
    void refresh_withAccessToken_isRejected() {
        String accessToken = jwtService.generateAccessToken(user);

        assertThatThrownBy(() -> service.refresh(new RefreshTokenRequest(accessToken)))
                .isInstanceOf(InvalidTokenException.class)
                .hasMessageContaining("not a valid refresh token");
        verify(refreshTokenRepository, never()).findByTokenHash(any());
    }

    @Test
    void refresh_validJwtButUnknownInDatabase_isRejected() {
        String unknown = jwtService.generateRefreshToken(user);
        when(refreshTokenRepository.findByTokenHash(TokenHasher.hash(unknown))).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.refresh(new RefreshTokenRequest(unknown)))
                .isInstanceOf(InvalidTokenException.class)
                .hasMessageContaining("not recognized");
    }

    @Test
    void refresh_replayOfRevokedToken_revokesAllSessionsOfTheUser() {
        String raw = jwtService.generateRefreshToken(user);
        RefreshToken replayed = RefreshToken.builder()
                .tokenHash(TokenHasher.hash(raw)).user(user).revoked(true)
                .expiresAt(LocalDateTime.now().plusDays(1)).build();
        RefreshToken otherSession1 = RefreshToken.builder().tokenHash("h1").user(user).revoked(false)
                .expiresAt(LocalDateTime.now().plusDays(1)).build();
        RefreshToken otherSession2 = RefreshToken.builder().tokenHash("h2").user(user).revoked(false)
                .expiresAt(LocalDateTime.now().plusDays(1)).build();
        when(refreshTokenRepository.findByTokenHash(TokenHasher.hash(raw))).thenReturn(Optional.of(replayed));
        when(refreshTokenRepository.findAllValidByUser(1L)).thenReturn(List.of(otherSession1, otherSession2));

        assertThatThrownBy(() -> service.refresh(new RefreshTokenRequest(raw)))
                .isInstanceOf(TokenAlreadyUsedException.class);

        assertThat(otherSession1.isRevoked()).isTrue();
        assertThat(otherSession2.isRevoked()).isTrue();
        verify(refreshTokenRepository).saveAll(List.of(otherSession1, otherSession2));
    }

    @Test
    void refresh_tokenExpiredInDatabase_isRejected() {
        String raw = jwtService.generateRefreshToken(user);
        RefreshToken stored = RefreshToken.builder()
                .tokenHash(TokenHasher.hash(raw)).user(user).revoked(false)
                .expiresAt(LocalDateTime.now().minusMinutes(1)).build();
        when(refreshTokenRepository.findByTokenHash(TokenHasher.hash(raw))).thenReturn(Optional.of(stored));

        assertThatThrownBy(() -> service.refresh(new RefreshTokenRequest(raw)))
                .isInstanceOf(TokenExpiredException.class);
        assertThat(stored.isRevoked()).isFalse();
    }

    @Test
    void refresh_userNoLongerExists_isRejected() {
        String raw = jwtService.generateRefreshToken(user);
        RefreshToken stored = RefreshToken.builder()
                .tokenHash(TokenHasher.hash(raw)).user(user).revoked(false)
                .expiresAt(LocalDateTime.now().plusDays(1)).build();
        when(refreshTokenRepository.findByTokenHash(TokenHasher.hash(raw))).thenReturn(Optional.of(stored));
        when(userRepository.findByEmail("fatima@emsi.ma")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.refresh(new RefreshTokenRequest(raw)))
                .isInstanceOf(InvalidTokenException.class)
                .hasMessageContaining("User not found");
    }

    @Test
    @Disabled("BUG CONNU : un refresh token JWT expiré/malformé lève une JwtException non gérée -> HTTP 500 "
            + "au lieu de 401. À activer après avoir converti les JwtException en InvalidTokenException/TokenExpiredException dans refresh().")
    void refresh_expiredJwt_shouldBeTranslatedToABusinessException() {
        JwtService expiredIssuer = TestData.jwtService(ACCESS_MS, -1_000L);
        String expired = expiredIssuer.generateRefreshToken(user);

        assertThatThrownBy(() -> service.refresh(new RefreshTokenRequest(expired)))
                .isInstanceOfAny(InvalidTokenException.class, TokenExpiredException.class);
    }

    // ---------- logout ----------

    @Test
    void logout_nullToken_isNoOpButStillSucceeds() {
        MessageResponse response = service.logout(null);

        assertThat(response.message()).isEqualTo("Logout successful");
        verify(refreshTokenRepository, never()).findByTokenHash(any());
    }

    @Test
    void logout_knownToken_revokesIt() {
        AuthenticationResponse issued = service.issueTokens(user);
        RefreshToken stored = storedTokenFor(issued);

        MessageResponse response = service.logout(issued.refreshToken());

        assertThat(stored.isRevoked()).isTrue();
        assertThat(response.message()).isEqualTo("Logout successful");
    }

    @Test
    void logout_unknownToken_succeedsWithoutRevealingAnything() {
        when(refreshTokenRepository.findByTokenHash(any())).thenReturn(Optional.empty());

        MessageResponse response = service.logout("whatever");

        assertThat(response.message()).isEqualTo("Logout successful");
        verify(refreshTokenRepository, never()).save(any(RefreshToken.class));
    }

    // ---------- revokeAll / deleteAll ----------

    @Test
    void revokeAllRefreshTokens_revokesEveryValidToken() {
        RefreshToken a = RefreshToken.builder().tokenHash("a").user(user).build();
        RefreshToken b = RefreshToken.builder().tokenHash("b").user(user).build();
        when(refreshTokenRepository.findAllValidByUser(1L)).thenReturn(List.of(a, b));

        service.revokeAllRefreshTokens(user);

        assertThat(a.isRevoked()).isTrue();
        assertThat(b.isRevoked()).isTrue();
        verify(refreshTokenRepository).saveAll(List.of(a, b));
    }

    @Test
    void revokeAllRefreshTokens_withNoValidToken_doesNotSave() {
        when(refreshTokenRepository.findAllValidByUser(1L)).thenReturn(List.of());

        service.revokeAllRefreshTokens(user);

        verify(refreshTokenRepository, never()).saveAll(anyList());
    }

    @Test
    void deleteAll_delegatesToRepository() {
        service.deleteAll();

        verify(refreshTokenRepository).deleteAll();
    }
}
