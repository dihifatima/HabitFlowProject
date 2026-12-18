package org.emsi.HabitFlowProject.handller;

import jakarta.validation.ValidationException;
import org.emsi.HabitFlowProject.controller.facade.ClientCategoryController;
import org.emsi.HabitFlowProject.controller.facade.HabitController;
import org.emsi.HabitFlowProject.controller.facade.NotificationController;
import org.emsi.HabitFlowProject.controller.facade.NotificationPreferenceController;
import org.emsi.HabitFlowProject.controller.facade.ReminderController;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.Set;


@Order(Ordered.HIGHEST_PRECEDENCE)
// MODIFIÉ (US 6.6) : ajout de NotificationController et NotificationPreferenceController
// -> une fréquence invalide (ex. "HOURLY") ou un id non numérique renvoie 400 au lieu de 500.
@RestControllerAdvice(assignableTypes = {HabitController.class, ClientCategoryController.class,
        ReminderController.class, NotificationController.class, NotificationPreferenceController.class})
public class HabitInputExceptionHandler {
    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ExceptionResponse invalidBody() {
        return validationError("Le corps JSON contient des données ou des champs invalides.");
    }

    @ExceptionHandler({MethodArgumentTypeMismatchException.class, HandlerMethodValidationException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ExceptionResponse invalidParameter() {
        return validationError("Identifiant, filtre ou paramètre de pagination invalide.");
    }

    @ExceptionHandler(ValidationException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ExceptionResponse invalidSort(ValidationException exception) {
        return validationError(exception.getMessage());
    }

    private ExceptionResponse validationError(String message) {
        return ExceptionResponse.builder().validationErrors(Set.of(message)).build();
    }
}
