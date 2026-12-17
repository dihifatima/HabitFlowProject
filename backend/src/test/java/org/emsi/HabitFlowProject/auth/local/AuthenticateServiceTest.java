package org.emsi.HabitFlowProject.auth.local;

import jakarta.mail.MessagingException;
import org.emsi.HabitFlowProject.email.EmailService;
import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.exception.AccountLockedException;
import org.emsi.HabitFlowProject.exception.EmailAlreadyExistsException;
import org.emsi.HabitFlowProject.exception.InvalidTokenException;
import org.emsi.HabitFlowProject.exception.RoleNotFoundException;
import org.emsi.HabitFlowProject.exception.TokenAlreadyUsedException;
import org.emsi.HabitFlowProject.exception.TokenExpiredException;
import org.emsi.HabitFlowProject.exception.UserNotAuthenticatedException;
import org.emsi.HabitFlowProject.role.Role;
import org.emsi.HabitFlowProject.role.RoleRepository;
import org.emsi.HabitFlowProject.security.BruteForceProtectionService;
import org.emsi.HabitFlowProject.testutil.TestData;
import org.emsi.HabitFlowProject.user.Token;
import org.emsi.HabitFlowProject.user.TokenRepository;
import org.emsi.HabitFlowProject.user.User;
import org.emsi.HabitFlowProject.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuthenticateServiceTest {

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

    private Client user;

    @BeforeEach
    void setUp() {
        user = TestData.client(1L, EMAIL);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
    }

    // =====================================================================
    // register
    // =====================================================================

    private RegistrationRequest registration() {
        return RegistrationRequest.builder()
                .firstname("Fatima").lastname("Dihi").email("new@emsi.ma").password("Passw0rd!").build();
    }

    @Test
    void register_success_savesDisabledClientWithEncodedPasswordThenSendsEmail() throws Exception {
        Role clientRole = TestData.role("CLIENT");
        when(userRepository.findByEmail("new@emsi.ma")).thenReturn(Optional.empty());
        when(roleRepository.findByName("CLIENT")).thenReturn(Optional.of(clientRole));
        when(passwordEncoder.encode("Passw0rd!")).thenReturn("ENCODED");

        MessageResponse response = service.register(registration());

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        InOrder order = inOrder(userRepository, emailService);
        order.verify(userRepository).save(captor.capture());
        order.verify(emailService).sendValidationEmail(captor.getValue());

        assertThat(captor.getValue()).isInstanceOf(Client.class);
        User saved = captor.getValue();
        assertThat(saved.getEmail()).isEqualTo("new@emsi.ma");
        assertThat(saved.getFirstname()).isEqualTo("Fatima");
        assertThat(saved.getPassword()).isEqualTo("ENCODED").isNotEqualTo("Passw0rd!");
        assertThat(saved.isEnabled()).isFalse();
        assertThat(saved.isAccountLocked()).isFalse();
        assertThat(saved.getRoles()).containsExactly(clientRole);
        assertThat(response.message()).contains("Registration successful");
    }

    @Test
    void register_existingEmail_throwsAndSavesNothing() throws Exception {
        when(userRepository.findByEmail("new@emsi.ma")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> service.register(registration()))
                .isInstanceOf(EmailAlreadyExistsException.class)
                .hasMessageContaining("new@emsi.ma");

        verify(userRepository, never()).save(any(User.class));
        verifyNoInteractions(emailService);
    }

    @Test
    void register_missingClientRole_throwsRoleNotFound() {
        when(userRepository.findByEmail("new@emsi.ma")).thenReturn(Optional.empty());
        when(roleRepository.findByName("CLIENT")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.register(registration()))
                .isInstanceOf(RoleNotFoundException.class);

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void register_emailSendingFails_propagatesMessagingException() throws Exception {
        when(userRepository.findByEmail("new@emsi.ma")).thenReturn(Optional.empty());
        when(roleRepository.findByName("CLIENT")).thenReturn(Optional.of(TestData.role("CLIENT")));
        when(passwordEncoder.encode(anyString())).thenReturn("ENCODED");
        doThrow(new MessagingException("smtp down")).when(emailService).sendValidationEmail(any(User.class));

        assertThatThrownBy(() -> service.register(registration()))
                .isInstanceOf(MessagingException.class);
    }

    // =====================================================================
    // authenticate (login)
    // =====================================================================

    private AuthenticateRequest login(String password) {
        return AuthenticateRequest.builder().email(EMAIL).password(password).build();
    }

    private AuthenticationResponse tokens() {
        return AuthenticationResponse.builder()
                .accessToken("access").refreshToken("refresh").roles(List.of("CLIENT")).fullName("Fatima Dihi").build();
    }

    @Test
    void authenticate_success_resetsBruteForceCounterAndIssuesTokens() {
        Authentication auth = mock(Authentication.class);
        when(auth.getPrincipal()).thenReturn(user);
        when(authenticationManager.authenticate(any())).thenReturn(auth);
        when(authTokenService.issueTokens(user)).thenReturn(tokens());

        AuthenticationResponse response = service.authenticate(login("Passw0rd!"));

        assertThat(response.accessToken()).isEqualTo("access");
        assertThat(response.refreshToken()).isEqualTo("refresh");
        verify(bruteForceProtectionService).onAuthenticationSuccess(user);
        verify(bruteForceProtectionService, never()).onAuthenticationFailure(anyString());
    }

    @Test
    void authenticate_wrongPassword_countsFailureAndRethrows() {
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("bad"));

        assertThatThrownBy(() -> service.authenticate(login("wrong-password")))
                .isInstanceOf(BadCredentialsException.class);

        verify(bruteForceProtectionService).onAuthenticationFailure(EMAIL);
        verify(authTokenService, never()).issueTokens(any(User.class));
    }

    @Test
    void authenticate_unknownEmail_stillGoesThroughAuthenticationManagerAndCountsFailure() {
        when(userRepository.findByEmail("ghost@emsi.ma")).thenReturn(Optional.empty());
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("bad"));
        AuthenticateRequest request = AuthenticateRequest.builder().email("ghost@emsi.ma").password("whatever1").build();

        assertThatThrownBy(() -> service.authenticate(request)).isInstanceOf(BadCredentialsException.class);

        // même chemin que pour un vrai compte : pas de fuite sur l'existence de l'email
        verify(bruteForceProtectionService).onAuthenticationFailure("ghost@emsi.ma");
        verify(bruteForceProtectionService, never()).autoUnlockIfExpired(any(User.class));
    }

    @Test
    void authenticate_lockedAccount_throwsBeforeCheckingPassword() {
        LocalDateTime until = LocalDateTime.now().plusMinutes(5);
        user.setAccountLocked(true);
        user.setLockedUntil(until);

        assertThatThrownBy(() -> service.authenticate(login("Passw0rd!")))
                .isInstanceOfSatisfying(AccountLockedException.class,
                        ex -> assertThat(ex.getLockedUntil()).isEqualTo(until));

        verifyNoInteractions(authenticationManager);
    }

    @Test
    void authenticate_lockExpired_autoUnlocksThenAuthenticates() {
        user.setAccountLocked(true);
        user.setLockedUntil(LocalDateTime.now().minusMinutes(1));
        doAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setAccountLocked(false);
            return null;
        }).when(bruteForceProtectionService).autoUnlockIfExpired(user);
        Authentication auth = mock(Authentication.class);
        when(auth.getPrincipal()).thenReturn(user);
        when(authenticationManager.authenticate(any())).thenReturn(auth);
        when(authTokenService.issueTokens(user)).thenReturn(tokens());

        AuthenticationResponse response = service.authenticate(login("Passw0rd!"));

        assertThat(response).isNotNull();
        verify(authenticationManager).authenticate(any());
    }

    @Test
    void authenticate_disabledAccount_propagatesAndIsNotCountedAsBruteForce() {
        when(authenticationManager.authenticate(any())).thenThrow(new DisabledException("disabled"));

        assertThatThrownBy(() -> service.authenticate(login("Passw0rd!")))
                .isInstanceOf(DisabledException.class);

        verify(bruteForceProtectionService, never()).onAuthenticationFailure(anyString());
    }

    // =====================================================================
    // activateAccount
    // =====================================================================

    @Test
    void activateAccount_validToken_enablesUserAndMarksTokenValidated() throws Exception {
        user.setEnabled(false);
        Token token = Token.builder().token("123456").expiredAt(LocalDateTime.now().plusMinutes(10)).user(user).build();
        when(tokenRepository.findByToken("123456")).thenReturn(Optional.of(token));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        service.activateAccount("123456");

        assertThat(user.isEnabled()).isTrue();
        assertThat(token.getValidateAt()).isNotNull();
        verify(userRepository).save(user);
        verify(tokenRepository).save(token);
    }

    @Test
    void activateAccount_unknownToken_throwsInvalidToken() {
        when(tokenRepository.findByToken("000000")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.activateAccount("000000"))
                .isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void activateAccount_expiredToken_resendsEmailAndThrowsExpired() throws Exception {
        user.setEnabled(false);
        Token token = Token.builder().token("123456").expiredAt(LocalDateTime.now().minusMinutes(1)).user(user).build();
        when(tokenRepository.findByToken("123456")).thenReturn(Optional.of(token));

        assertThatThrownBy(() -> service.activateAccount("123456"))
                .isInstanceOf(TokenExpiredException.class);

        verify(emailService).sendValidationEmail(user);
        assertThat(user.isEnabled()).isFalse();
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void activateAccount_userDeletedMeanwhile_throwsInvalidToken() {
        Token token = Token.builder().token("123456").expiredAt(LocalDateTime.now().plusMinutes(10)).user(user).build();
        when(tokenRepository.findByToken("123456")).thenReturn(Optional.of(token));
        when(userRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.activateAccount("123456"))
                .isInstanceOf(InvalidTokenException.class)
                .hasMessageContaining("User not found");
    }

    // =====================================================================
    // getCurrentUser
    // =====================================================================

    @Test
    void getCurrentUser_nullAuthentication_throws() {
        assertThatThrownBy(() -> service.getCurrentUser(null))
                .isInstanceOf(UserNotAuthenticatedException.class);
    }

    @Test
    void getCurrentUser_notAuthenticated_throws() {
        Authentication auth = mock(Authentication.class);
        when(auth.isAuthenticated()).thenReturn(false);

        assertThatThrownBy(() -> service.getCurrentUser(auth))
                .isInstanceOf(UserNotAuthenticatedException.class);
    }

    @Test
    void getCurrentUser_authenticated_returnsIdentityAndRoles() {
        Authentication auth = mock(Authentication.class);
        when(auth.isAuthenticated()).thenReturn(true);
        when(auth.getPrincipal()).thenReturn(user);

        UserResponse response = service.getCurrentUser(auth);

        assertThat(response.getId()).isEqualTo(1L);
        assertThat(response.getEmail()).isEqualTo(EMAIL);
        assertThat(response.getFullName()).isEqualTo("Fatima Dihi");
        assertThat(response.getRoles()).containsExactly("CLIENT");
    }

    // =====================================================================
    // forgotPassword
    // =====================================================================

    @Test
    void forgotPassword_unknownEmail_returnsGenericMessageAndSendsNothing() throws Exception {
        when(userRepository.findByEmail("ghost@emsi.ma")).thenReturn(Optional.empty());

        MessageResponse response = service.forgotPassword(new ForgotPasswordRequest("ghost@emsi.ma"));

        assertThat(response.message()).isEqualTo("If this email exists, a reset code has been sent");
        verify(tokenRepository, never()).save(any(Token.class));
        verify(emailService, never()).sendPasswordResetEmail(any(User.class), anyString());
    }

    @Test
    void forgotPassword_knownEmail_createsFifteenMinuteCodeAndSendsIt() throws Exception {
        when(emailService.generateActiveCode(6)).thenReturn("654321");

        LocalDateTime before = LocalDateTime.now();
        MessageResponse response = service.forgotPassword(new ForgotPasswordRequest(EMAIL));
        LocalDateTime after = LocalDateTime.now();

        ArgumentCaptor<Token> captor = ArgumentCaptor.forClass(Token.class);
        verify(tokenRepository).save(captor.capture());
        Token saved = captor.getValue();
        assertThat(saved.getToken()).isEqualTo("654321");
        assertThat(saved.getUser()).isSameAs(user);
        assertThat(saved.isRevoked()).isFalse();
        assertThat(saved.getExpiredAt()).isBetween(before.plusMinutes(15), after.plusMinutes(15));
        verify(emailService).sendPasswordResetEmail(user, "654321");
        // même réponse que pour un email inconnu : pas d'énumération de comptes
        assertThat(response.message()).isEqualTo("If this email exists, a reset code has been sent");
    }

    // =====================================================================
    // resetPassword
    // =====================================================================

    private ResetPasswordRequest reset(String token) {
        return ResetPasswordRequest.builder().token(token).newPassword("NewPassw0rd").build();
    }

    private Token validResetToken() {
        return Token.builder().token("123456")
                .expiredAt(LocalDateTime.now().plusMinutes(10)).revoked(false).user(user).build();
    }

    @Test
    void resetPassword_success_changesPasswordBurnsTokenAndRevokesAllSessions() {
        Token token = validResetToken();
        when(tokenRepository.findByToken("123456")).thenReturn(Optional.of(token));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(passwordEncoder.encode("NewPassw0rd")).thenReturn("ENCODED-NEW");

        MessageResponse response = service.resetPassword(reset("123456"));

        assertThat(user.getPassword()).isEqualTo("ENCODED-NEW");
        assertThat(token.isRevoked()).isTrue();
        assertThat(token.getValidateAt()).isNotNull();
        verify(userRepository).save(user);
        verify(tokenRepository).save(token);
        verify(authTokenService).revokeAllRefreshTokens(user);
        assertThat(response.message()).isEqualTo("Password reset successful");
    }

    @Test
    void resetPassword_unknownCode_throwsInvalidToken() {
        when(tokenRepository.findByToken("999999")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.resetPassword(reset("999999")))
                .isInstanceOf(InvalidTokenException.class);
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void resetPassword_expiredCode_throwsExpired() {
        Token token = validResetToken();
        token.setExpiredAt(LocalDateTime.now().minusSeconds(1));
        when(tokenRepository.findByToken("123456")).thenReturn(Optional.of(token));

        assertThatThrownBy(() -> service.resetPassword(reset("123456")))
                .isInstanceOf(TokenExpiredException.class);
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void resetPassword_revokedCode_throwsAlreadyUsed() {
        Token token = validResetToken();
        token.setRevoked(true);
        when(tokenRepository.findByToken("123456")).thenReturn(Optional.of(token));

        assertThatThrownBy(() -> service.resetPassword(reset("123456")))
                .isInstanceOf(TokenAlreadyUsedException.class);
        verify(authTokenService, never()).revokeAllRefreshTokens(any(User.class));
    }

    @Test
    void resetPassword_alreadyValidatedCode_throwsAlreadyUsed() {
        Token token = validResetToken();
        token.setValidateAt(LocalDateTime.now().minusMinutes(2));
        when(tokenRepository.findByToken("123456")).thenReturn(Optional.of(token));

        assertThatThrownBy(() -> service.resetPassword(reset("123456")))
                .isInstanceOf(TokenAlreadyUsedException.class);
    }

    @Test
    void resetPassword_userDeletedMeanwhile_throwsInvalidToken() {
        Token token = validResetToken();
        when(tokenRepository.findByToken("123456")).thenReturn(Optional.of(token));
        when(userRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.resetPassword(reset("123456")))
                .isInstanceOf(InvalidTokenException.class);
    }

    // =====================================================================
    // délégations simples
    // =====================================================================

    @Test
    void refreshToken_delegatesToAuthTokenService() {
        RefreshTokenRequest request = new RefreshTokenRequest("raw");
        when(authTokenService.refresh(request)).thenReturn(tokens());

        assertThat(service.refreshToken(request).accessToken()).isEqualTo("access");
    }

    @Test
    void logout_delegatesToAuthTokenService() {
        when(authTokenService.logout("raw")).thenReturn(new MessageResponse("Logout successful"));

        assertThat(service.logout("raw").message()).isEqualTo("Logout successful");
    }

    @Test
    void deleteAllUsers_clearsTokensRefreshTokensAndUsers() {
        service.deleteAllUsers();

        verify(tokenRepository).deleteAll();
        verify(authTokenService).deleteAll();
        verify(userRepository).deleteAll();
    }
}
