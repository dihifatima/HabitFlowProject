package org.emsi.HabitFlowProject.dto;

import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.emsi.HabitFlowProject.controller.dto.HabitCreateRequest;
import org.emsi.HabitFlowProject.controller.dto.HabitUpdateRequest;
import org.emsi.HabitFlowProject.enumeration.HabitFrequency;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class HabitRequestValidationTest {
    private static final ValidatorFactory VALIDATORS = Validation.buildDefaultValidatorFactory();

    @AfterAll
    static void closeValidator() {
        VALIDATORS.close();
    }

    @Test
    void acceptsDocumentedBoundariesAndOptionalDescription() {
        var request = new HabitCreateRequest("a".repeat(90), null, 1L, "u".repeat(16),
                HabitFrequency.WEEKLY, LocalDate.of(2026, 12, 13), new BigDecimal("999999999.999"));
        assertThat(VALIDATORS.getValidator().validate(request)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-0.001", "1.1234", "1000000000"})
    void rejectsInvalidInitialTargets(String target) {
        var request = new HabitCreateRequest("Lire", "description", 1L, "pages",
                HabitFrequency.DAILY, LocalDate.of(2026, 12, 13), new BigDecimal(target));
        assertThat(VALIDATORS.getValidator().validate(request))
                .extracting(error -> error.getPropertyPath().toString())
                .containsOnly("initialTarget");
    }

    @Test
    void requiresCreationFieldsAndBoundsUpdate() {
        var invalidCreate = new HabitCreateRequest(" ", "d".repeat(401), 0L, "u".repeat(17),
                null, null, null);
        var invalidUpdate = new HabitUpdateRequest("a".repeat(91), "d".repeat(401), null);

        assertThat(VALIDATORS.getValidator().validate(invalidCreate))
                .extracting(error -> error.getPropertyPath().toString())
                .containsExactlyInAnyOrder("title", "description", "categoryId", "unit",
                        "frequency", "startDate", "initialTarget");
        assertThat(VALIDATORS.getValidator().validate(invalidUpdate))
                .extracting(error -> error.getPropertyPath().toString())
                .containsExactlyInAnyOrder("title", "description", "categoryId");
    }
}
