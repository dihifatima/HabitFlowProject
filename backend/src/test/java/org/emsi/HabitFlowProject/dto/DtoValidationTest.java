package org.emsi.HabitFlowProject.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.emsi.HabitFlowProject.auth.local.AuthenticateRequest;
import org.emsi.HabitFlowProject.auth.local.ForgotPasswordRequest;
import org.emsi.HabitFlowProject.auth.local.RefreshTokenRequest;
import org.emsi.HabitFlowProject.auth.local.RegistrationRequest;
import org.emsi.HabitFlowProject.auth.local.ResetPasswordRequest;
import org.emsi.HabitFlowProject.controller.dto.DeleteAccountRequest;
import org.emsi.HabitFlowProject.controller.dto.UpdatePasswordRequest;
import org.emsi.HabitFlowProject.controller.dto.UpdateProfilePictureRequest;
import org.emsi.HabitFlowProject.controller.dto.UpdateProfileRequest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Valide les annotations Bean Validation des DTO avec le vrai Validator (sans Spring) :
 * ce sont ces messages que le GlobalExceptionHandler renvoie dans "validationErrors".
 */
class DtoValidationTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void init() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void close() {
        factory.close();
    }

    private static <T> Set<String> messages(T dto) {
        return validator.validate(dto).stream().map(ConstraintViolation::getMessage).collect(Collectors.toSet());
    }

    // ---------- RegistrationRequest ----------

    private RegistrationRequest.RegistrationRequestBuilder validRegistration() {
        return RegistrationRequest.builder().firstname("Fatima").lastname("Dihi")
                .email("fatima@emsi.ma").password("Passw0rd!");
    }

    @Test
    void registration_valid_hasNoViolation() {
        assertThat(messages(validRegistration().build())).isEmpty();
    }

    @Test
    void registration_blankNames_areRejected() {
        assertThat(messages(validRegistration().firstname(" ").lastname("").build()))
                .contains("Firstname is mandatory", "Lastname is mandatory");
    }

    @ParameterizedTest
    @ValueSource(strings = {"not-an-email", "missing-at.emsi.ma", "@no-local.ma"})
    void registration_malformedEmail_isRejected(String email) {
        assertThat(messages(validRegistration().email(email).build())).contains("Email is not well formatted");
    }

    @Test
    void registration_passwordOf7Chars_isRejected_andOf8CharsAccepted() {
        assertThat(messages(validRegistration().password("1234567").build()))
                .contains("Password should be at least 8 characters long");
        assertThat(messages(validRegistration().password("12345678").build())).isEmpty();
    }

    @Test
    void registration_nullPassword_isRejected() {
        assertThat(messages(validRegistration().password(null).build())).contains("Password is mandatory");
    }

    // ---------- AuthenticateRequest ----------

    @Test
    void login_valid_hasNoViolation() {
        assertThat(messages(AuthenticateRequest.builder().email("fatima@emsi.ma").password("Passw0rd!").build())).isEmpty();
    }

    @Test
    void login_missingFields_areRejected() {
        assertThat(messages(AuthenticateRequest.builder().build()))
                .contains("Email is mandatory", "Password is mandatory");
    }

    @Test
    void login_badEmailAndShortPassword_areRejected() {
        assertThat(messages(AuthenticateRequest.builder().email("oops").password("short").build()))
                .contains("Email is not well formatted", "Password should be 8 characters long minimum");
    }

    // ---------- ForgotPasswordRequest / ResetPasswordRequest ----------

    @Test
    void forgotPassword_requiresWellFormedEmail() {
        assertThat(messages(new ForgotPasswordRequest("fatima@emsi.ma"))).isEmpty();
        assertThat(messages(new ForgotPasswordRequest(null))).contains("Email is mandatory");
        assertThat(messages(new ForgotPasswordRequest("oops"))).contains("Email is not well formatted");
    }

    @Test
    void resetPassword_requiresTokenAndPasswordOfAtLeast8Chars() {
        assertThat(messages(ResetPasswordRequest.builder().token("123456").newPassword("NewPassw0rd").build())).isEmpty();
        assertThat(messages(ResetPasswordRequest.builder().token("").newPassword("short").build()))
                .contains("Token is mandatory", "Password should be 8 characters long minimum");
    }

    // ---------- RefreshTokenRequest ----------

    @Test
    void refreshTokenRequest_blank_isRejected() {
        assertThat(messages(new RefreshTokenRequest("  "))).contains("Refresh token is mandatory");
        assertThat(messages(new RefreshTokenRequest(null))).contains("Refresh token is mandatory");
        assertThat(messages(new RefreshTokenRequest("eyJ.abc.def"))).isEmpty();
    }

    // ---------- DTO du profil ----------

    @Test
    void updatePassword_requiresBothPasswords_andMinLengthForTheNewOne() {
        assertThat(messages(UpdatePasswordRequest.builder().currentPassword("Old").newPassword("NewPassw0rd").build())).isEmpty();
        assertThat(messages(UpdatePasswordRequest.builder().currentPassword("").newPassword("short").build()))
                .contains("Current password is mandatory", "Password should be 8 characters long minimum");
    }

    @Test
    void updateProfile_requiresBothNames() {
        assertThat(messages(UpdateProfileRequest.builder().firstname("A").lastname("B").build())).isEmpty();
        assertThat(messages(UpdateProfileRequest.builder().firstname("").lastname(null).build()))
                .contains("Firstname is mandatory", "Lastname is mandatory");
    }

    @Test
    void updateProfilePicture_requiresUrl() {
        assertThat(messages(UpdateProfilePictureRequest.builder().profilePicture("").build()))
                .contains("profilePicture URL is mandatory");
    }

    @Test
    void deleteAccount_requiresPassword() {
        assertThat(messages(new DeleteAccountRequest(""))).contains("Password is mandatory");
        assertThat(messages(new DeleteAccountRequest("Passw0rd!"))).isEmpty();
    }
}
