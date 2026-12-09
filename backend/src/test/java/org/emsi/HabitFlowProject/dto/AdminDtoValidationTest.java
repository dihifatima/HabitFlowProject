package org.emsi.HabitFlowProject.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.emsi.HabitFlowProject.controller.dto.BlockClientRequest;
import org.emsi.HabitFlowProject.controller.dto.CategoryRequest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Bean Validation des DTO admin (CategoryRequest, BlockClientRequest), avec le vrai Validator.
 */
class AdminDtoValidationTest {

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

    private static <T> Set<String> invalidFields(T dto) {
        return validator.validate(dto).stream()
                .map(v -> v.getPropertyPath().toString())
                .collect(Collectors.toSet());
    }

    // ---------- CategoryRequest ----------

    @Test
    void categoryRequest_valid_hasNoViolation() {
        assertThat(validator.validate(new CategoryRequest("Sport", "dumbbell"))).isEmpty();
    }

    @Test
    void categoryRequest_iconIsOptional() {
        assertThat(validator.validate(new CategoryRequest("Sport", null))).isEmpty();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   "})
    void categoryRequest_blankName_isRejectedWithFrenchMessage(String name) {
        Set<ConstraintViolation<CategoryRequest>> violations = validator.validate(new CategoryRequest(name, null));

        Set<String> messages = violations.stream().map(ConstraintViolation::getMessage).collect(Collectors.toSet());
        assertThat(messages).contains("Le nom est obligatoire");
        assertThat(invalidFields(new CategoryRequest(name, null))).contains("name");
    }

    @Test
    void categoryRequest_nameBoundary_100ok_101ko() {
        assertThat(validator.validate(new CategoryRequest("a".repeat(100), null))).isEmpty();
        assertThat(invalidFields(new CategoryRequest("a".repeat(101), null))).containsExactly("name");
    }

    @Test
    void categoryRequest_iconBoundary_50ok_51ko() {
        assertThat(validator.validate(new CategoryRequest("Sport", "i".repeat(50)))).isEmpty();
        assertThat(invalidFields(new CategoryRequest("Sport", "i".repeat(51)))).containsExactly("icon");
    }

    // ---------- BlockClientRequest ----------

    @Test
    void blockClientRequest_nullReason_isAllowed() {
        assertThat(validator.validate(new BlockClientRequest(null))).isEmpty();
    }

    @Test
    void blockClientRequest_reasonBoundary_255ok_256ko() {
        assertThat(validator.validate(new BlockClientRequest("r".repeat(255)))).isEmpty();
        assertThat(invalidFields(new BlockClientRequest("r".repeat(256)))).containsExactly("reason");
    }
}
