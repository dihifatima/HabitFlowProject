package org.emsi.HabitFlowProject.config;

import org.emsi.HabitFlowProject.entity.Admin;
import org.emsi.HabitFlowProject.role.Role;
import org.emsi.HabitFlowProject.role.RoleRepository;
import org.emsi.HabitFlowProject.testutil.TestData;
import org.emsi.HabitFlowProject.user.User;
import org.emsi.HabitFlowProject.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AdminInitializerTest {

    private static final String EMAIL = "admin@test.local";
    private static final String PASSWORD = "Test1234!";

    @Mock
    private UserRepository userRepository;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private PasswordEncoder passwordEncoder;

    private AdminInitializer initializer;

    @BeforeEach
    void setUp() {
        initializer = new AdminInitializer(userRepository, roleRepository, passwordEncoder);
        ReflectionTestUtils.setField(initializer, "adminEmail", EMAIL);
        ReflectionTestUtils.setField(initializer, "adminPassword", PASSWORD);
        when(passwordEncoder.encode(PASSWORD)).thenReturn("ENCODED");
    }

    // =====================================================================
    // Aucun admin en base -> création
    // =====================================================================

    @Test
    void run_noAdminYet_createsEnabledUnlockedAdminWithEncodedPassword() {
        Role adminRole = TestData.role("ADMIN");
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());
        when(roleRepository.findByName("ADMIN")).thenReturn(Optional.of(adminRole));

        initializer.run();

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        User saved = captor.getValue();

        assertThat(saved).isInstanceOf(Admin.class);
        assertThat(saved.getEmail()).isEqualTo(EMAIL);
        assertThat(saved.getPassword()).isEqualTo("ENCODED").isNotEqualTo(PASSWORD);
        assertThat(saved.isEnabled()).isTrue();
        assertThat(saved.isAccountLocked()).isFalse();
        assertThat(saved.getRoles()).containsExactly(adminRole);
        verify(roleRepository, never()).save(any());
    }

    @Test
    void run_noAdminAndNoAdminRole_createsTheRoleFirst() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());
        when(roleRepository.findByName("ADMIN")).thenReturn(Optional.empty());
        when(roleRepository.save(any(Role.class))).thenAnswer(inv -> inv.getArgument(0));

        initializer.run();

        ArgumentCaptor<Role> roleCaptor = ArgumentCaptor.forClass(Role.class);
        verify(roleRepository).save(roleCaptor.capture());
        assertThat(roleCaptor.getValue().getName()).isEqualTo("ADMIN");

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        assertThat(userCaptor.getValue().getRoles()).extracting(Role::getName).containsExactly("ADMIN");
    }

    // =====================================================================
    // Admin déjà présent
    // =====================================================================

    @Test
    void run_adminExistsWithSamePassword_doesNothing() {
        User existing = TestData.client(1L, EMAIL);
        existing.setPassword("ENCODED-OLD");
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(existing));
        when(passwordEncoder.matches(PASSWORD, "ENCODED-OLD")).thenReturn(true);

        initializer.run();

        verify(userRepository, never()).save(any());
        verify(roleRepository, never()).save(any());
        verify(passwordEncoder, never()).encode(any());
    }

    @Test
    void run_adminExistsWithDifferentPassword_resyncsPasswordAndClearsBruteForceLock() {
        User existing = TestData.client(1L, EMAIL);
        existing.setPassword("ENCODED-OLD");
        existing.setAccountLocked(true);
        existing.setFailedAttempts(5);
        existing.setLockLevel(2);
        existing.setLockedUntil(LocalDateTime.now().plusHours(1));
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(existing));
        when(passwordEncoder.matches(PASSWORD, "ENCODED-OLD")).thenReturn(false);

        initializer.run();

        assertThat(existing.getPassword()).isEqualTo("ENCODED");
        assertThat(existing.isAccountLocked()).isFalse();
        assertThat(existing.getFailedAttempts()).isZero();
        assertThat(existing.getLockLevel()).isZero();
        assertThat(existing.getLockedUntil()).isNull();
        verify(userRepository).save(existing);
    }

    @Test
    void run_isIdempotent_secondRunDoesNotCreateASecondAdmin() {
        User existing = TestData.client(1L, EMAIL);
        existing.setPassword("ENCODED");
        when(userRepository.findByEmail(EMAIL))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(existing));
        when(roleRepository.findByName("ADMIN")).thenReturn(Optional.of(TestData.role("ADMIN")));
        when(passwordEncoder.matches(PASSWORD, "ENCODED")).thenReturn(true);

        initializer.run();
        initializer.run();

        verify(userRepository).save(any(User.class)); // une seule fois, au premier passage
    }

    // =====================================================================
    // Configuration : les expressions @Value doivent être des placeholders valides
    // =====================================================================

    @Test
    void valueAnnotations_areWellFormedPlaceholders() throws Exception {
        for (String field : new String[]{"adminEmail", "adminPassword"}) {
            Value value = AdminInitializer.class.getDeclaredField(field).getAnnotation(Value.class);

            assertThat(value).as("@Value présent sur %s", field).isNotNull();
            // Un "${app.admin.password" (accolade fermante oubliée) n'est PAS résolu par Spring :
            // la chaîne littérale serait injectée comme mot de passe.
            assertThat(value.value())
                    .as("@Value de %s doit être de la forme ${propriete}", field)
                    .matches("\\$\\{[^{}]+\\}");
        }
    }
}
