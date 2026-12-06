package org.emsi.HabitFlowProject.handller;

import jakarta.mail.MessagingException;
import org.emsi.HabitFlowProject.exception.AccountLockedException;
import org.emsi.HabitFlowProject.exception.EmailAlreadyExistsException;
import org.emsi.HabitFlowProject.exception.GoogleAuthUnavailableException;
import org.emsi.HabitFlowProject.exception.InvalidTokenException;
import org.emsi.HabitFlowProject.exception.RoleNotFoundException;
import org.emsi.HabitFlowProject.exception.TokenAlreadyUsedException;
import org.emsi.HabitFlowProject.exception.TokenExpiredException;
import org.emsi.HabitFlowProject.exception.UserNotAuthenticatedException;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;

import java.io.IOException;
import java.lang.reflect.Method;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    // ---------- authentification ----------

    @Test
    void lockedException_returns401WithLockedCode() {
        ResponseEntity<ExceptionResponse> response = handler.handleException(new LockedException("locked"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody().getBusinessErrorCode()).isEqualTo(302);
    }

    @Test
    void disabledException_returns401WithDisabledCode() {
        ResponseEntity<ExceptionResponse> response = handler.handleException(new DisabledException("disabled"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody().getBusinessErrorCode()).isEqualTo(303);
    }

    @Test
    void badCredentials_returnsGenericMessageNeverTheRealCause() {
        ResponseEntity<ExceptionResponse> response =
                handler.handleException(new BadCredentialsException("password does not match for fatima@emsi.ma"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody().getBusinessErrorCode()).isEqualTo(304);
        assertThat(response.getBody().getError()).isEqualTo(BusinessErrorCodes.BAD_CREDENTIAL.getDescription());
        assertThat(response.getBody().getError()).doesNotContain("fatima@emsi.ma");
    }

    @Test
    void usernameNotFound_isIndistinguishableFromBadCredentials() {
        ResponseEntity<ExceptionResponse> unknownUser = handler.handleException(new UsernameNotFoundException("User not found"));
        ResponseEntity<ExceptionResponse> wrongPassword = handler.handleException(new BadCredentialsException("bad"));

        assertThat(unknownUser.getStatusCode()).isEqualTo(wrongPassword.getStatusCode());
        assertThat(unknownUser.getBody().getBusinessErrorCode()).isEqualTo(wrongPassword.getBody().getBusinessErrorCode());
        assertThat(unknownUser.getBody().getError()).isEqualTo(wrongPassword.getBody().getError());
    }

    @Test
    void accountLocked_exposesLockedUntilAndRetryAfterSeconds() {
        LocalDateTime until = LocalDateTime.now().plusMinutes(5);

        ResponseEntity<ExceptionResponse> response = handler.handleException(new AccountLockedException("locked", until));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody().getBusinessErrorCode()).isEqualTo(302);
        assertThat(response.getBody().getLockedUntil()).isEqualTo(until);
        assertThat(response.getBody().getRetryAfterSeconds()).isBetween(295L, 300L);
    }

    @Test
    void accountLocked_withDeadlineAlreadyPassed_neverReturnsNegativeRetryAfter() {
        ResponseEntity<ExceptionResponse> response =
                handler.handleException(new AccountLockedException("locked", LocalDateTime.now().minusMinutes(2)));

        assertThat(response.getBody().getRetryAfterSeconds()).isZero();
    }

    @Test
    void accountLocked_withoutDeadline_hasNoRetryAfter() {
        ResponseEntity<ExceptionResponse> response = handler.handleException(new AccountLockedException("locked", null));

        assertThat(response.getBody().getRetryAfterSeconds()).isNull();
        assertThat(response.getBody().getLockedUntil()).isNull();
    }

    // ---------- exceptions métier ----------

    @Test
    void emailAlreadyExists_returns409() {
        ResponseEntity<ExceptionResponse> response = handler.handleException(new EmailAlreadyExistsException("a@b.c"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody().getBusinessErrorCode()).isEqualTo(305);
        assertThat(response.getBody().getError()).isEqualTo("Email already exists: a@b.c");
    }

    @Test
    void invalidToken_returns400() {
        ResponseEntity<ExceptionResponse> response = handler.handleException(new InvalidTokenException("nope"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().getBusinessErrorCode()).isEqualTo(306);
        assertThat(response.getBody().getError()).isEqualTo("nope");
    }

    @Test
    void tokenExpired_returns410() {
        ResponseEntity<ExceptionResponse> response = handler.handleException(new TokenExpiredException("expired"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.GONE);
        assertThat(response.getBody().getBusinessErrorCode()).isEqualTo(307);
    }

    @Test
    void tokenAlreadyUsed_returns400() {
        ResponseEntity<ExceptionResponse> response = handler.handleException(new TokenAlreadyUsedException("used"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().getBusinessErrorCode()).isEqualTo(308);
    }

    @Test
    void roleNotFound_returns500WithoutDetails() {
        ResponseEntity<ExceptionResponse> response = handler.handleException(new RoleNotFoundException("CLIENT"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody().getBusinessErrorCode()).isEqualTo(309);
        assertThat(response.getBody().getError()).isNull();   // erreur de config serveur : rien n'est détaillé au client
    }

    @Test
    void userNotAuthenticated_returns401() {
        ResponseEntity<ExceptionResponse> response =
                handler.handleException(new UserNotAuthenticatedException("User is not authenticated"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody().getBusinessErrorCode()).isEqualTo(310);
    }

    @Test
    void googleUnavailable_returns503WithoutTechnicalCause() {
        ResponseEntity<ExceptionResponse> response =
                handler.handleException(new GoogleAuthUnavailableException("unreachable", new IOException("socket timeout 10.0.0.5")));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getBody().getBusinessErrorCode()).isEqualTo(311);
        assertThat(response.getBody().getError()).doesNotContain("socket").doesNotContain("10.0.0.5");
    }

    // ---------- validation ----------

    @Test
    void methodArgumentNotValid_returns400WithAllDistinctMessages() throws Exception {
        MethodArgumentNotValidException exception =
                validationException("Email is mandatory", "Password is mandatory", "Email is mandatory");

        ResponseEntity<ExceptionResponse> response = handler.handleException(exception);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().getValidationErrors())
                .containsExactlyInAnyOrder("Email is mandatory", "Password is mandatory");
    }

    // ---------- erreurs techniques ----------

    @Test
    void messagingException_returns500() {
        ResponseEntity<ExceptionResponse> response = handler.handleException(new MessagingException("smtp down"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody().getError()).isEqualTo("smtp down");
    }

    @Test
    void unexpectedException_returns500AndNeverLeaksTheMessage() {
        ResponseEntity<ExceptionResponse> response =
                handler.handleException(new IllegalStateException("jdbc:postgresql://prod-db:5432 password=secret"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody().getBusinessErrorDescription()).isEqualTo("Internal error, contact the admin");
        assertThat(response.getBody().getError()).isNull();
        assertThat(String.valueOf(response.getBody().getBusinessErrorDescription())).doesNotContain("secret");
    }

    @Test
    @Disabled("BUG CONNU : IllegalArgumentException (mot de passe actuel incorrect, fréquence de notification inconnue) "
            + "tombe dans le handler générique -> HTTP 500. Une erreur de saisie client devrait être un 400. "
            + "À activer après avoir ajouté un handler dédié (ou une exception métier).")
    void illegalArgument_shouldBeABadRequest() {
        ResponseEntity<ExceptionResponse> response =
                handler.handleException(new IllegalArgumentException("Current password is incorrect"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    // ---------- utilitaires ----------

    private static MethodArgumentNotValidException validationException(String... messages) throws NoSuchMethodException {
        BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "request");
        for (String message : messages) {
            bindingResult.addError(new ObjectError("request", message));
        }
        Method method = GlobalExceptionHandlerTest.class.getDeclaredMethod("dummyEndpoint", String.class);
        return new MethodArgumentNotValidException(new MethodParameter(method, 0), bindingResult);
    }

    @SuppressWarnings("unused")
    void dummyEndpoint(String body) {
    }
}
