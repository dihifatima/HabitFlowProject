package org.emsi.HabitFlowProject.handller;

import org.emsi.HabitFlowProject.exception.AccountBlockedException;
import org.emsi.HabitFlowProject.exception.CategoryAlreadyExistsException;
import org.emsi.HabitFlowProject.exception.CategoryInUseException;
import org.emsi.HabitFlowProject.exception.CategoryNotFoundException;
import org.emsi.HabitFlowProject.exception.ClientNotFoundException;
import org.emsi.HabitFlowProject.exception.ClientStatusException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Handlers ajoutés pour la gestion admin des clients et des catégories.
 * (Les handlers d'authentification sont couverts par GlobalExceptionHandlerTest.)
 */
class ClientAndCategoryExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    private void assertBody(ResponseEntity<Map<String, Object>> response, HttpStatus status,
                            String error, String message) {
        assertThat(response.getStatusCode()).isEqualTo(status);
        assertThat(response.getBody()).containsEntry("error", error).containsEntry("message", message);
    }

    // ---------- clients ----------

    @Test
    void clientNotFound_returns404() {
        assertBody(handler.handleClientNotFound(new ClientNotFoundException(7L)),
                HttpStatus.NOT_FOUND, "CLIENT_NOT_FOUND", "Client not found with id 7");
    }

    @Test
    void clientStatus_returns409() {
        assertBody(handler.handleClientStatus(new ClientStatusException("Client is already blocked")),
                HttpStatus.CONFLICT, "INVALID_CLIENT_STATUS", "Client is already blocked");
    }

    @Test
    void accountBlocked_returns403() {
        assertBody(handler.handleAccountBlocked(new AccountBlockedException("Your account has been blocked.")),
                HttpStatus.FORBIDDEN, "ACCOUNT_BLOCKED", "Your account has been blocked.");
    }

    // ---------- accès refusé ----------

    @Test
    void accessDenied_returns403WithGenericMessage_notTheInternalOne() {
        ResponseEntity<Map<String, Object>> response =
                handler.handleAccessDenied(new AccessDeniedException("internal detail xyz"));

        assertBody(response, HttpStatus.FORBIDDEN, "Forbidden", "You do not have permission to access this resource");
        assertThat(response.getBody().values()).doesNotContain("internal detail xyz");
    }

    // ---------- catégories ----------

    @Test
    void categoryNotFound_returns404() {
        assertBody(handler.handleCategoryNotFound(new CategoryNotFoundException(3L)),
                HttpStatus.NOT_FOUND, "CATEGORY_NOT_FOUND", "Category not found with id 3");
    }

    @Test
    void categoryAlreadyExists_returns409() {
        assertBody(handler.handleCategoryExists(new CategoryAlreadyExistsException("Sport")),
                HttpStatus.CONFLICT, "CATEGORY_ALREADY_EXISTS", "A category named 'Sport' already exists");
    }

    @Test
    void categoryInUse_returns409() {
        assertBody(handler.handleCategoryInUse(new CategoryInUseException("used by a habit")),
                HttpStatus.CONFLICT, "CATEGORY_IN_USE", "used by a habit");
    }
}
