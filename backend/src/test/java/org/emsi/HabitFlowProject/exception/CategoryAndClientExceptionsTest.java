package org.emsi.HabitFlowProject.exception;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CategoryAndClientExceptionsTest {

    @Test
    void categoryAlreadyExists_messageContainsTheName() {
        assertThat(new CategoryAlreadyExistsException("Sport"))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("A category named 'Sport' already exists");
    }

    @Test
    void categoryNotFound_messageContainsTheId() {
        assertThat(new CategoryNotFoundException(3L))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("Category not found with id 3");
    }

    @Test
    void categoryInUse_keepsTheGivenMessage() {
        assertThat(new CategoryInUseException("used")).hasMessage("used");
    }

    @Test
    void clientNotFound_messageContainsTheId() {
        assertThat(new ClientNotFoundException(7L))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("Client not found with id 7");
    }

    @Test
    void clientStatusAndAccountBlocked_keepTheGivenMessage() {
        assertThat(new ClientStatusException("bad status")).hasMessage("bad status");
        assertThat(new AccountBlockedException("blocked")).hasMessage("blocked");
    }
}
