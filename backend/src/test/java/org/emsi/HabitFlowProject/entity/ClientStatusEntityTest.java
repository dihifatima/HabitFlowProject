package org.emsi.HabitFlowProject.entity;

import org.emsi.HabitFlowProject.enumeration.ClientStatus;
import org.emsi.HabitFlowProject.testutil.TestData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Client.isAccountNonLocked() (statut admin + verrou brute-force) et callbacks JPA de Category.
 * Pas de base de données : on appelle directement les méthodes.
 */
class ClientStatusEntityTest {

    // =====================================================================
    // Client
    // =====================================================================

    @Test
    void newClient_isActiveByDefault() {
        assertThat(TestData.client(1L, "a@emsi.ma").getStatus()).isEqualTo(ClientStatus.ACTIVE);
    }

    @Test
    void activeAndNotLocked_isNonLocked() {
        assertThat(TestData.client(1L, "a@emsi.ma").isAccountNonLocked()).isTrue();
    }

    @Test
    void legacyClientWithNullStatus_isNonLocked() {
        Client client = TestData.client(1L, "a@emsi.ma");
        client.setStatus(null);

        assertThat(client.isAccountNonLocked()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = ClientStatus.class, names = {"BLOCKED", "ARCHIVED"})
    void blockedOrArchived_isLockedEvenIfBruteForceLockIsOff(ClientStatus status) {
        Client client = TestData.client(1L, "a@emsi.ma");
        client.setAccountLocked(false);
        client.setStatus(status);

        assertThat(client.isAccountNonLocked()).isFalse();
    }

    @Test
    void bruteForceLock_stillLocksAnActiveClient() {
        Client client = TestData.client(1L, "a@emsi.ma");
        client.setAccountLocked(true);

        assertThat(client.isAccountNonLocked()).isFalse();
    }

    @Test
    void unblockingAfterBruteForceExpiry_doesNotUnlockABlockedClient() {
        Client client = TestData.client(1L, "a@emsi.ma");
        client.setStatus(ClientStatus.BLOCKED);
        client.setAccountLocked(true);

        client.setAccountLocked(false); // ce que fait autoUnlockIfExpired

        assertThat(client.isAccountNonLocked()).isFalse();
    }

    // =====================================================================
    // Category
    // =====================================================================

    @Test
    void category_onCreate_setsCreatedAtAndUpdatedAtToTheSameInstant() {
        Category category = Category.builder().name("Sport").build();
        LocalDateTime before = LocalDateTime.now().minusSeconds(1);

        category.onCreate();

        assertThat(category.getCreatedAt()).isAfterOrEqualTo(before);
        assertThat(category.getUpdatedAt()).isEqualTo(category.getCreatedAt());
    }

    @Test
    void category_onUpdate_refreshesUpdatedAtButKeepsCreatedAt() {
        Category category = Category.builder().name("Sport").build();
        LocalDateTime createdAt = LocalDateTime.now().minusDays(2);
        LocalDateTime oldUpdate = createdAt;
        category.setCreatedAt(createdAt);
        category.setUpdatedAt(oldUpdate);

        category.onUpdate();

        assertThat(category.getCreatedAt()).isEqualTo(createdAt);
        assertThat(category.getUpdatedAt()).isAfter(oldUpdate);
    }
}
