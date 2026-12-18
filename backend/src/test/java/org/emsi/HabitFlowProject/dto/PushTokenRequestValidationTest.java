package org.emsi.HabitFlowProject.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.emsi.HabitFlowProject.controller.dto.PushTokenRequest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class PushTokenRequestValidationTest {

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

    private static Set<String> invalidFields(PushTokenRequest dto) {
        return validator.validate(dto).stream()
                .map(v -> v.getPropertyPath().toString())
                .collect(Collectors.toSet());
    }

    @Test
    void pushTokenRequest_valid_hasNoViolation() {
        assertThat(validator.validate(new PushTokenRequest("fcm-token-123"))).isEmpty();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   "})
    void pushTokenRequest_blankToken_isRejected(String token) {
        Set<ConstraintViolation<PushTokenRequest>> violations = validator.validate(new PushTokenRequest(token));

        assertThat(violations).isNotEmpty();
        assertThat(invalidFields(new PushTokenRequest(token))).containsExactly("token");
    }

    @Test
    void pushTokenRequest_lengthBoundary_512ok_513ko() {
        assertThat(validator.validate(new PushTokenRequest("t".repeat(512)))).isEmpty();
        assertThat(invalidFields(new PushTokenRequest("t".repeat(513)))).containsExactly("token");
    }
}