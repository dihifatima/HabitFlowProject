package org.emsi.HabitFlowProject.handller;

import jakarta.validation.ValidationException;
import org.emsi.HabitFlowProject.controller.facade.ClientCategoryController;
import org.emsi.HabitFlowProject.controller.facade.HabitController;
import org.emsi.HabitFlowProject.controller.facade.HabitGoalController;
import org.emsi.HabitFlowProject.controller.facade.HabitRecordController;
import org.emsi.HabitFlowProject.exception.HabitGoalConflictException;
import org.emsi.HabitFlowProject.exception.HabitGoalNotFoundException;
import org.emsi.HabitFlowProject.exception.HabitRecordNotFoundException;
import org.emsi.HabitFlowProject.exception.HabitRecordReplayConflictException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.Map;
import java.util.Set;


@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = {
        HabitController.class, ClientCategoryController.class, HabitGoalController.class, HabitRecordController.class
})
public class HabitInputExceptionHandler {
    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ExceptionResponse invalidBody() {
        return validationError("Le corps JSON contient des données ou des champs invalides.");
    }

    @ExceptionHandler({MethodArgumentTypeMismatchException.class, HandlerMethodValidationException.class,
            MissingServletRequestParameterException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ExceptionResponse invalidParameter() {
        return validationError("Identifiant ou paramètre de requête invalide.");
    }

    @ExceptionHandler(ValidationException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ExceptionResponse invalidRequest(ValidationException exception) {
        return validationError(exception.getMessage());
    }

    @ExceptionHandler(HabitGoalNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public Map<String, String> goalNotFound(HabitGoalNotFoundException exception) {
        return Map.of("error", "GOAL_NOT_FOUND", "message", exception.getMessage());
    }

    @ExceptionHandler(HabitGoalConflictException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public Map<String, String> goalConflict(HabitGoalConflictException exception) {
        return Map.of("error", exception.getCode(), "message", exception.getMessage());
    }

    @ExceptionHandler(HabitRecordReplayConflictException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public Map<String, String> recordReplayConflict(HabitRecordReplayConflictException exception) {
        return Map.of("error", "RECORD_REPLAY_CONFLICT", "message", exception.getMessage());
    }

    @ExceptionHandler(HabitRecordNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public Map<String, String> recordNotFound(HabitRecordNotFoundException exception) {
        return Map.of("error", "RECORD_NOT_FOUND", "message", exception.getMessage());
    }

    private ExceptionResponse validationError(String message) {
        return ExceptionResponse.builder().validationErrors(Set.of(message)).build();
    }
}
