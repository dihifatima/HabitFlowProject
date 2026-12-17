package org.emsi.HabitFlowProject.auth.google;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import org.emsi.HabitFlowProject.auth.local.AuthenticationResponse;
import org.emsi.HabitFlowProject.enumeration.ClientStatus;
import org.emsi.HabitFlowProject.exception.AccountBlockedException;
import org.emsi.HabitFlowProject.exception.AccountLockedException;
import org.emsi.HabitFlowProject.exception.GoogleAuthUnavailableException;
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
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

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
    @Mock
    private GoogleIdTokenVerifier verifier;

    private GoogleAuthService service;

    @BeforeEach
    void setUp() {
        service = new GoogleAuthService(roleRepository, userRepository, authTokenService, bruteForceProtectionService, verifier);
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

    @Test
    void verifiedIdentityCreatesAnActiveClientAndIssuesTokens() throws Exception {
        verifiedPayload("g.user@gmail.com", true);
        when(roleRepository.findByName("CLIENT")).thenReturn(Optional.of(TestData.role("CLIENT")));
        var issued = AuthenticationResponse.builder().accessToken("test-access").build();
        when(authTokenService.issueTokens(any(Client.class))).thenReturn(issued);

        assertThat(service.authenticate(request())).isSameAs(issued);

        var client = org.mockito.ArgumentCaptor.forClass(Client.class);
        verify(authTokenService).issueTokens(client.capture());
        assertThat(client.getValue().getProvider()).isEqualTo(AuthProvider.GOOGLE);
        assertThat(client.getValue().isEnabled()).isTrue();
        assertThat(client.getValue().getEmail()).isEqualTo("g.user@gmail.com");
    }

    @Test
    void rejectsMissingAndUnverifiedIdentityBeforeLookingUpAnAccount() throws Exception {
        assertThatThrownBy(() -> service.authenticate(request())).isInstanceOf(BadCredentialsException.class);
        verifiedPayload("g.user@gmail.com", false);
        assertThatThrownBy(() -> service.authenticate(request())).isInstanceOf(BadCredentialsException.class);
        verifiedPayload("", true);
        assertThatThrownBy(() -> service.authenticate(request())).isInstanceOf(BadCredentialsException.class);
        verifiedPayload(null, true);
        assertThatThrownBy(() -> service.authenticate(request())).isInstanceOf(BadCredentialsException.class);
        verifyNoInteractions(userRepository, authTokenService);
    }

    @Test
    void serviceFailureDoesNotBecomeInvalidCredentials() throws Exception {
        when(verifier.verify("identity-token")).thenThrow(new IOException("test"));
        assertThatThrownBy(() -> service.authenticate(request())).isInstanceOf(GoogleAuthUnavailableException.class);
        verifyNoInteractions(userRepository, authTokenService);
    }

    @Test
    void googleDoesNotBypassClientAccessRestrictions() throws Exception {
        String email = "g.user@gmail.com";
        verifiedPayload(email, true);
        Client client = TestData.client(1L, email);
        when(userRepository.findByEmail(email)).thenReturn(Optional.of(client));
        client.setStatus(ClientStatus.BLOCKED);
        assertThatThrownBy(() -> service.authenticate(request())).isInstanceOf(AccountBlockedException.class);
        client.setStatus(ClientStatus.ARCHIVED);
        assertThatThrownBy(() -> service.authenticate(request())).isInstanceOf(BadCredentialsException.class);
        client.setStatus(ClientStatus.ACTIVE);
        client.setAccountLocked(true);
        assertThatThrownBy(() -> service.authenticate(request())).isInstanceOf(AccountLockedException.class);
        client.setAccountLocked(false);
        client.setEnabled(false);
        assertThatThrownBy(() -> service.authenticate(request())).isInstanceOf(DisabledException.class);
        verifyNoInteractions(authTokenService);
    }

    private void verifiedPayload(String email, boolean verified) throws GeneralSecurityException, IOException {
        var payload = new GoogleIdToken.Payload();
        payload.setEmail(email);
        payload.setEmailVerified(verified);
        var token = mock(GoogleIdToken.class);
        when(token.getPayload()).thenReturn(payload);
        when(verifier.verify("identity-token")).thenReturn(token);
    }

    private GoogleAuthenticateRequest request() {
        var request = new GoogleAuthenticateRequest();
        request.setIdToken("identity-token");
        return request;
    }
}
