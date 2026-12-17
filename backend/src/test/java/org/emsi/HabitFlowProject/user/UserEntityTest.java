package org.emsi.HabitFlowProject.user;

import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.enumeration.AuthProvider;
import org.emsi.HabitFlowProject.enumeration.NotificationFrequency;
import org.emsi.HabitFlowProject.testutil.TestData;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class UserEntityTest {

    @Test
    void newUser_hasSafeDefaults() {
        User user = User.builder().email("a@b.c").build();

        assertThat(user.getProvider()).isEqualTo(AuthProvider.LOCAL);
        assertThat(user.getFailedAttempts()).isZero();
        assertThat(user.getLockLevel()).isZero();
        assertThat(user.isAccountLocked()).isFalse();
        assertThat(user.isEnabled()).isFalse();           // un compte doit être activé explicitement
        assertThat(user.getLockedUntil()).isNull();
    }

    @Test
    void newClient_hasDefaultNotificationSettings() {
        Client client = Client.builder().email("a@b.c").build();

        assertThat(client.isNotificationsEnabled()).isFalse();
        assertThat(client.getNotificationFrequency()).isEqualTo(NotificationFrequency.REALTIME);
        assertThat(client.isOnboardingCompleted()).isFalse();
    }

    @Test
    void userDetailsContract_usesEmailAsUsernameAndReflectsFlags() {
        Client client = TestData.client(1L, "fatima@emsi.ma");

        assertThat(client.getUsername()).isEqualTo("fatima@emsi.ma");
        assertThat(client.getName()).isEqualTo("fatima@emsi.ma");
        assertThat(client.isAccountNonExpired()).isTrue();
        assertThat(client.isCredentialsNonExpired()).isTrue();
        assertThat(client.isAccountNonLocked()).isTrue();
        assertThat(client.isEnabled()).isTrue();

        client.setAccountLocked(true);
        client.setEnabled(false);

        assertThat(client.isAccountNonLocked()).isFalse();
        assertThat(client.isEnabled()).isFalse();
    }

    @Test
    void getFullName_joinsFirstAndLastName() {
        assertThat(TestData.client(1L, "a@b.c").getFullName()).isEqualTo("Fatima Dihi");
    }

    @Test
    void getAuthorities_areTheRawRoleNames_withoutRolePrefix() {
        Client client = TestData.client(1L, "a@b.c");
        client.setRoles(List.of(TestData.role("CLIENT"), TestData.role("ADMIN")));

        // Les autorités sont "CLIENT" / "ADMIN" (pas "ROLE_ADMIN") : donc hasRole('ADMIN') de
        // @PreAuthorize ne peut jamais matcher -> à corriger (hasAuthority('ADMIN') ou préfixe ROLE_).
        assertThat(client.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactly("CLIENT", "ADMIN");
    }
}
