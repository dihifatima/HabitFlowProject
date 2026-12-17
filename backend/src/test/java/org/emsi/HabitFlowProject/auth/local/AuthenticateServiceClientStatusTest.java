package org.emsi.HabitFlowProject.auth.local;

import org.emsi.HabitFlowProject.email.EmailService;
import org.emsi.HabitFlowProject.entity.Admin;
import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.enumeration.ClientStatus;
import org.emsi.HabitFlowProject.exception.AccountBlockedException;
import org.emsi.HabitFlowProject.role.RoleRepository;
import org.emsi.HabitFlowProject.security.BruteForceProtectionService;
import org.emsi.HabitFlowProject.testutil.TestData;
import org.emsi.HabitFlowProject.user.TokenRepository;
import org.emsi.HabitFlowProject.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Login et statut admin du client (BLOCKED / ARCHIVED). Complète AuthenticateServiceTest.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuthenticateServiceClientStatusTest {

    private static final String EMAIL = "fatima@emsi.ma";

    @Mock
    private RoleRepository roleRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private TokenRepository tokenRepository;
    @Mock
    private AuthTokenService authTokenService;
    @Mock
    private BruteForceProtectionService bruteForceProtectionService;
    @Mock
    private EmailService emailService;
    @Mock
    private AuthenticationManager authenticationManager;

    @InjectMocks
    private AuthenticateService service;

    private Client client;

    @BeforeEach
    void setUp() {
        client = TestData.client(1L, EMAIL);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(client));
    }

    private AuthenticateRequest login() {
        return AuthenticateRequest.builder().email(EMAIL).password("Passw0rd!").build();
    }

    private AuthenticationResponse tokens() {
        return AuthenticationResponse.builder()
                .accessToken("access").refreshToken("refresh").roles(List.of("CLIENT")).fullName("Fatima Dihi").build();
    }

    private void stubSuccessfulAuthenticationFor(Object principal) {
        Authentication auth = mock(Authentication.class);
        when(auth.getPrincipal()).thenReturn(principal);
        when(authenticationManager.authenticate(any())).thenReturn(auth);
        when(authTokenService.issueTokens(any())).thenReturn(tokens());
    }

    @Test
    void authenticate_blockedClient_throwsAccountBlockedBeforeAnyPasswordCheck() {
        client.setStatus(ClientStatus.BLOCKED);

        assertThatThrownBy(() -> service.authenticate(login()))
                .isInstanceOf(AccountBlockedException.class)
                .hasMessage("Your account has been blocked. Please contact support.");

        verifyNoInteractions(authenticationManager, authTokenService);
        verify(bruteForceProtectionService, never()).onAuthenticationFailure(anyString());
    }

    @Test
    void authenticate_blockedClientAlsoBruteForceLocked_reportsBlockedNotLocked() {
        client.setStatus(ClientStatus.BLOCKED);
        client.setAccountLocked(true);
        client.setLockedUntil(LocalDateTime.now().plusMinutes(10));

        assertThatThrownBy(() -> service.authenticate(login()))
                .isInstanceOf(AccountBlockedException.class);

        // le contrôle de statut passe avant le déverrouillage automatique anti brute-force
        verify(bruteForceProtectionService, never()).autoUnlockIfExpired(any());
    }

    @Test
    void authenticate_archivedClient_looksLikeBadCredentialsToHideTheAccount() {
        client.setStatus(ClientStatus.ARCHIVED);

        assertThatThrownBy(() -> service.authenticate(login()))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage("Bad credentials");

        verifyNoInteractions(authenticationManager, authTokenService);
    }

    @Test
    void authenticate_legacyClientWithNullStatus_canStillLogIn() {
        client.setStatus(null);
        stubSuccessfulAuthenticationFor(client);

        AuthenticationResponse response = service.authenticate(login());

        assertThat(response.accessToken()).isEqualTo("access");
        verify(bruteForceProtectionService).onAuthenticationSuccess(client);
    }

    @Test
    void authenticate_adminUser_isNotSubjectToClientStatusChecks() {
        Admin admin = Admin.builder().id(2L).email("admin@emsi.ma").password("encoded").enabled(true).build();
        when(userRepository.findByEmail("admin@emsi.ma")).thenReturn(Optional.of(admin));
        stubSuccessfulAuthenticationFor(admin);

        AuthenticationResponse response = service.authenticate(
                AuthenticateRequest.builder().email("admin@emsi.ma").password("Passw0rd!").build());

        assertThat(response.refreshToken()).isEqualTo("refresh");
        verify(authenticationManager).authenticate(any());
    }
}
