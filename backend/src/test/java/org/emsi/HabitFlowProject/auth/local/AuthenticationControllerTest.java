package org.emsi.HabitFlowProject.auth.local;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.emsi.HabitFlowProject.exception.AccountLockedException;
import org.emsi.HabitFlowProject.exception.EmailAlreadyExistsException;
import org.emsi.HabitFlowProject.exception.InvalidTokenException;
import org.emsi.HabitFlowProject.handller.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.hasItem;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Test "slice" sans contexte Spring : on monte uniquement AuthenticationController + GlobalExceptionHandler
 * (donc ni JwtFilter ni SecurityConfig : la sécurité des routes relève d'un test d'intégration).
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuthenticationControllerTest {

    private final ObjectMapper json = new ObjectMapper();

    @Mock
    private AuthenticateService authenticateService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new AuthenticationController(authenticateService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private String body(Map<String, ?> map) throws Exception {
        return json.writeValueAsString(map);
    }

    private AuthenticationResponse tokens() {
        return AuthenticationResponse.builder()
                .accessToken("access-jwt").refreshToken("refresh-jwt").roles(List.of("CLIENT")).fullName("Fatima Dihi").build();
    }

    // ---------- POST /auth/register ----------

    @Test
    void register_validBody_returns202WithMessage() throws Exception {
        when(authenticateService.register(any(RegistrationRequest.class)))
                .thenReturn(new MessageResponse("Registration successful"));

        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("firstname", "Fatima", "lastname", "Dihi",
                                "email", "fatima@emsi.ma", "password", "Passw0rd!"))))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.message").value("Registration successful"));
    }

    @Test
    void register_invalidBody_returns400WithValidationErrorsAndNeverCallsService() throws Exception {
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("firstname", "", "lastname", "Dihi",
                                "email", "not-an-email", "password", "short"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors", hasItem("Firstname is mandatory")))
                .andExpect(jsonPath("$.validationErrors", hasItem("Email is not well formatted")))
                .andExpect(jsonPath("$.validationErrors", hasItem("Password should be at least 8 characters long")));

        verifyNoInteractions(authenticateService);
    }

    @Test
    void register_existingEmail_returns409() throws Exception {
        when(authenticateService.register(any(RegistrationRequest.class)))
                .thenThrow(new EmailAlreadyExistsException("fatima@emsi.ma"));

        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("firstname", "Fatima", "lastname", "Dihi",
                                "email", "fatima@emsi.ma", "password", "Passw0rd!"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.businessErrorCode").value(305));
    }

    // ---------- POST /auth/login ----------

    @Test
    void login_validCredentials_returns200WithTokens() throws Exception {
        when(authenticateService.authenticate(any(AuthenticateRequest.class))).thenReturn(tokens());

        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("email", "fatima@emsi.ma", "password", "Passw0rd!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("access-jwt"))
                .andExpect(jsonPath("$.refreshToken").value("refresh-jwt"))
                .andExpect(jsonPath("$.roles[0]").value("CLIENT"));
    }

    @Test
    void login_badCredentials_returns401WithGenericCode() throws Exception {
        when(authenticateService.authenticate(any(AuthenticateRequest.class)))
                .thenThrow(new BadCredentialsException("bad"));

        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("email", "fatima@emsi.ma", "password", "wrong-password"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.businessErrorCode").value(304));
    }

    @Test
    void login_lockedAccount_returns401WithRetryInformation() throws Exception {
        when(authenticateService.authenticate(any(AuthenticateRequest.class)))
                .thenThrow(new AccountLockedException("locked", LocalDateTime.now().plusMinutes(5)));

        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("email", "fatima@emsi.ma", "password", "Passw0rd!"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.businessErrorCode").value(302))
                .andExpect(jsonPath("$.retryAfterSeconds").exists())
                .andExpect(jsonPath("$.lockedUntil").exists());
    }

    @Test
    void login_missingEmail_returns400() throws Exception {
        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("password", "Passw0rd!"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors", hasItem("Email is mandatory")));

        verifyNoInteractions(authenticateService);
    }

    @Test
    @Disabled("BUG CONNU : un JSON malformé lève HttpMessageNotReadableException, absorbée par le handler "
            + "@ExceptionHandler(Exception.class) -> HTTP 500 au lieu de 400 (idem 405 / paramètre manquant). "
            + "À activer après avoir étendu ResponseEntityExceptionHandler ou ajouté des handlers dédiés.")
    void login_malformedJson_shouldBeABadRequest() throws Exception {
        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest());
    }

    // ---------- POST /auth/refresh ----------

    @Test
    void refresh_validBody_returnsNewTokens() throws Exception {
        when(authenticateService.refreshToken(any(RefreshTokenRequest.class))).thenReturn(tokens());

        mockMvc.perform(post("/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("refreshToken", "refresh-jwt"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("access-jwt"));
    }

    @Test
    void refresh_blankToken_returns400() throws Exception {
        mockMvc.perform(post("/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("refreshToken", ""))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors", hasItem("Refresh token is mandatory")));
    }

    @Test
    void refresh_invalidToken_returns400WithBusinessCode() throws Exception {
        when(authenticateService.refreshToken(any(RefreshTokenRequest.class)))
                .thenThrow(new InvalidTokenException("Refresh token not recognized"));

        mockMvc.perform(post("/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("refreshToken", "unknown"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.businessErrorCode").value(306));
    }

    // ---------- POST /auth/logout ----------

    @Test
    void logout_passesTheRefreshTokenFromTheBody() throws Exception {
        when(authenticateService.logout("refresh-jwt")).thenReturn(new MessageResponse("Logout successful"));

        mockMvc.perform(post("/auth/logout").contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("refreshToken", "refresh-jwt"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Logout successful"));

        verify(authenticateService).logout("refresh-jwt");
    }

    // ---------- GET /auth/activate-account ----------

    @Test
    void activateAccount_withToken_returns200() throws Exception {
        mockMvc.perform(get("/auth/activate-account").param("token", "123456"))
                .andExpect(status().isOk());

        verify(authenticateService).activateAccount("123456");
    }

    // ---------- POST /auth/forgot-password & /auth/reset-password ----------

    @Test
    void forgotPassword_returnsTheGenericMessage() throws Exception {
        when(authenticateService.forgotPassword(any(ForgotPasswordRequest.class)))
                .thenReturn(new MessageResponse("If this email exists, a reset code has been sent"));

        mockMvc.perform(post("/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("email", "anyone@emsi.ma"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("If this email exists, a reset code has been sent"));
    }

    @Test
    void forgotPassword_malformedEmail_returns400() throws Exception {
        mockMvc.perform(post("/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("email", "oops"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors", hasItem("Email is not well formatted")));
    }

    @Test
    void resetPassword_validBody_returns200() throws Exception {
        when(authenticateService.resetPassword(any(ResetPasswordRequest.class)))
                .thenReturn(new MessageResponse("Password reset successful"));

        mockMvc.perform(post("/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("token", "123456", "newPassword", "NewPassw0rd"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Password reset successful"));
    }

    @Test
    void resetPassword_shortPassword_returns400() throws Exception {
        mockMvc.perform(post("/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("token", "123456", "newPassword", "short"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors", hasItem("Password should be 8 characters long minimum")));

        verifyNoInteractions(authenticateService);
    }
}
