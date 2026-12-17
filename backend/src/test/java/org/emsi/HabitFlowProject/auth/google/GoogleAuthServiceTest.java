package org.emsi.HabitFlowProject.auth.google;

import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.enumeration.AuthProvider;
import org.emsi.HabitFlowProject.auth.local.AuthTokenService;
import org.emsi.HabitFlowProject.role.Role;
import org.emsi.HabitFlowProject.role.RoleRepository;
import org.emsi.HabitFlowProject.security.BruteForceProtectionService;
import org.emsi.HabitFlowProject.testutil.TestData;
import org.emsi.HabitFlowProject.user.User;
import org.emsi.HabitFlowProject.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * La vérification du idToken Google (GoogleIdTokenVerifier construit en dur dans authenticate())
 * n'est pas testable en unitaire sans accès réseau : voir la recommandation de refactor dans le rapport
 * (injecter le verifier comme bean). On teste ici la création du compte Google, qui est de la logique métier pure.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class GoogleAuthServiceTest {

    @Mock
    private RoleRepository roleRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private AuthTokenService authTokenService;
    @Mock
    private BruteForceProtectionService bruteForceProtectionService;

    private GoogleAuthService service;

    @BeforeEach
    void setUp() {
        service = new GoogleAuthService(roleRepository, userRepository, authTokenService, bruteForceProtectionService);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void createGoogleUser_buildsEnabledClientWithGoogleProviderAndNoPassword() {
        Role clientRole = TestData.role("CLIENT");
        when(roleRepository.findByName("CLIENT")).thenReturn(Optional.of(clientRole));

        User created = ReflectionTestUtils.invokeMethod(service, "createGoogleUser", "g.user@gmail.com", "Fatima", "Dihi");

        assertThat(created).isInstanceOf(Client.class);
        assertThat(created.getEmail()).isEqualTo("g.user@gmail.com");
        assertThat(created.getFullName()).isEqualTo("Fatima Dihi");
        assertThat(created.getPassword()).isNull();
        assertThat(created.isEnabled()).isTrue();          // pas d'email d'activation : Google a déjà vérifié l'email
        assertThat(created.isAccountLocked()).isFalse();
        assertThat(created.getProvider()).isEqualTo(AuthProvider.GOOGLE);
        assertThat(created.getRoles()).containsExactly(clientRole);
        verify(userRepository).save(created);
    }

    @Test
    void createGoogleUser_withoutClientRole_failsFast() {
        when(roleRepository.findByName("CLIENT")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(service, "createGoogleUser", "g.user@gmail.com", "F", "D"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("CLIENT role not found");
    }
}
