package org.emsi.HabitFlowProject.service.impl;

import org.emsi.HabitFlowProject.controller.dto.DeleteAccountRequest;
import org.emsi.HabitFlowProject.controller.dto.ProfileResponse;
import org.emsi.HabitFlowProject.controller.dto.UpdateNotificationsRequest;
import org.emsi.HabitFlowProject.controller.dto.UpdatePasswordRequest;
import org.emsi.HabitFlowProject.controller.dto.UpdateProfilePictureRequest;
import org.emsi.HabitFlowProject.controller.dto.UpdateProfileRequest;
import org.emsi.HabitFlowProject.entity.Admin;
import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.enumeration.NotificationFrequency;
import org.emsi.HabitFlowProject.testutil.TestData;
import org.emsi.HabitFlowProject.user.Token;
import org.emsi.HabitFlowProject.user.TokenRepository;
import org.emsi.HabitFlowProject.user.User;
import org.emsi.HabitFlowProject.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProfileClientServiceImplTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private TokenRepository tokenRepository;
    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private ProfileClientServiceImpl service;

    private Client client;
    private Authentication auth;

    @BeforeEach
    void setUp() {
        client = TestData.client(1L, "fatima@emsi.ma");
        auth = mock(Authentication.class);
        when(auth.isAuthenticated()).thenReturn(true);
        when(auth.getPrincipal()).thenReturn(client);
        when(userRepository.findById(1L)).thenReturn(Optional.of(client));
    }

    // ---------- authentification requise ----------

    @Test
    void getProfile_nullAuthentication_throwsBadCredentials() {
        assertThatThrownBy(() -> service.getProfile(null)).isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void getProfile_notAuthenticated_throwsBadCredentials() {
        when(auth.isAuthenticated()).thenReturn(false);

        assertThatThrownBy(() -> service.getProfile(auth)).isInstanceOf(BadCredentialsException.class);
    }

    // ---------- getProfile ----------

    @Test
    void getProfile_mapsClientFieldsAndDefaults() {
        client.setProfilePicture("https://img/p.png");

        ProfileResponse profile = service.getProfile(auth);

        assertThat(profile.getId()).isEqualTo(1L);
        assertThat(profile.getEmail()).isEqualTo("fatima@emsi.ma");
        assertThat(profile.getFullName()).isEqualTo("Fatima Dihi");
        assertThat(profile.getRoles()).containsExactly("CLIENT");
        assertThat(profile.getProfilePicture()).isEqualTo("https://img/p.png");
        assertThat(profile.isNotificationEnabled()).isFalse();
        assertThat(profile.getNotificationFrequency()).isEqualTo("REALTIME");
        assertThat(profile.isOnboardingCompleted()).isFalse();
    }

    @Test
    void getProfile_userDisappearedFromDatabase_throws() {
        when(userRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getProfile(auth))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("User not found");
    }

    @Test
    void getProfile_forAdmin_returnsBasicFieldsWithoutClientSpecificOnes() {
        Admin admin = Admin.builder().id(2L).firstname("Ad").lastname("Min").email("admin@emsi.ma")
                .roles(List.of(TestData.role("ADMIN"))).build();
        Authentication adminAuth = mock(Authentication.class);
        when(adminAuth.isAuthenticated()).thenReturn(true);
        when(adminAuth.getPrincipal()).thenReturn(admin);
        when(userRepository.findById(2L)).thenReturn(Optional.of(admin));

        ProfileResponse profile = service.getProfile(adminAuth);

        assertThat(profile.getRoles()).containsExactly("ADMIN");
        assertThat(profile.getNotificationFrequency()).isNull();
        assertThat(profile.getProfilePicture()).isNull();
    }

    // ---------- updateProfile ----------

    @Test
    void updateProfile_changesNamesAndPersists() {
        ProfileResponse profile = service.updateProfile(auth,
                UpdateProfileRequest.builder().firstname("Nouvelle").lastname("Identité").build());

        assertThat(client.getFirstname()).isEqualTo("Nouvelle");
        assertThat(client.getLastname()).isEqualTo("Identité");
        assertThat(profile.getFullName()).isEqualTo("Nouvelle Identité");
        verify(userRepository).save(client);
    }

    // ---------- updateProfilePicture ----------

    @Test
    void updateProfilePicture_forClient_setsPicture() {
        ProfileResponse profile = service.updateProfilePicture(auth,
                UpdateProfilePictureRequest.builder().profilePicture("https://img/new.png").build());

        assertThat(client.getProfilePicture()).isEqualTo("https://img/new.png");
        assertThat(profile.getProfilePicture()).isEqualTo("https://img/new.png");
        verify(userRepository).save(client);
    }

    @Test
    void updateProfilePicture_forNonClient_isIgnoredWithoutError() {
        Admin admin = Admin.builder().id(2L).firstname("Ad").lastname("Min").email("admin@emsi.ma")
                .roles(List.of(TestData.role("ADMIN"))).build();
        Authentication adminAuth = mock(Authentication.class);
        when(adminAuth.isAuthenticated()).thenReturn(true);
        when(adminAuth.getPrincipal()).thenReturn(admin);
        when(userRepository.findById(2L)).thenReturn(Optional.of(admin));

        ProfileResponse profile = service.updateProfilePicture(adminAuth,
                UpdateProfilePictureRequest.builder().profilePicture("https://img/x.png").build());

        assertThat(profile.getProfilePicture()).isNull();
    }

    // ---------- updatePassword ----------

    @Test
    void updatePassword_wrongCurrentPassword_throwsAndChangesNothing() {
        when(passwordEncoder.matches("wrong", "encoded-password")).thenReturn(false);

        assertThatThrownBy(() -> service.updatePassword(auth,
                UpdatePasswordRequest.builder().currentPassword("wrong").newPassword("NewPassw0rd").build()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Current password is incorrect");

        assertThat(client.getPassword()).isEqualTo("encoded-password");
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void updatePassword_success_encodesNewPasswordAndExpiresActiveCodes() {
        Token t1 = Token.builder().expired(false).revoked(false).build();
        Token t2 = Token.builder().expired(false).revoked(false).build();
        when(passwordEncoder.matches("OldPassw0rd", "encoded-password")).thenReturn(true);
        when(passwordEncoder.encode("NewPassw0rd")).thenReturn("ENCODED-NEW");
        when(tokenRepository.findAllValidTokenByUser(1L)).thenReturn(List.of(t1, t2));

        service.updatePassword(auth,
                UpdatePasswordRequest.builder().currentPassword("OldPassw0rd").newPassword("NewPassw0rd").build());

        assertThat(client.getPassword()).isEqualTo("ENCODED-NEW");
        verify(userRepository).save(client);
        assertThat(t1.isExpired()).isTrue();
        assertThat(t1.isRevoked()).isTrue();
        assertThat(t2.isExpired()).isTrue();
        assertThat(t2.isRevoked()).isTrue();
        verify(tokenRepository).saveAll(List.of(t1, t2));
    }

    @Test
    void updatePassword_googleAccountWithoutPassword_isRejected() {
        client.setPassword(null);
        when(passwordEncoder.matches("anything", null)).thenReturn(false);

        assertThatThrownBy(() -> service.updatePassword(auth,
                UpdatePasswordRequest.builder().currentPassword("anything").newPassword("NewPassw0rd").build()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ---------- updateNotifications ----------

    @Test
    void updateNotifications_validFrequency_isApplied() {
        ProfileResponse profile = service.updateNotifications(auth,
                UpdateNotificationsRequest.builder().notificationsEnabled(true).notificationFrequency("DAILY_SUMMARY").build());

        assertThat(client.isNotificationsEnabled()).isTrue();
        assertThat(client.getNotificationFrequency()).isEqualTo(NotificationFrequency.DAILY_SUMMARY);
        assertThat(profile.isNotificationEnabled()).isTrue();
        assertThat(profile.getNotificationFrequency()).isEqualTo("DAILY_SUMMARY");
        verify(userRepository).save(client);
    }

    @Test
    void updateNotifications_unknownFrequency_throwsIllegalArgument() {
        assertThatThrownBy(() -> service.updateNotifications(auth,
                UpdateNotificationsRequest.builder().notificationsEnabled(true).notificationFrequency("EVERY_SECOND").build()))
                .isInstanceOf(IllegalArgumentException.class);

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void updateNotifications_nullFrequency_throws() {
        assertThatThrownBy(() -> service.updateNotifications(auth,
                UpdateNotificationsRequest.builder().notificationsEnabled(true).notificationFrequency(null).build()))
                .isInstanceOf(NullPointerException.class);
    }

    // ---------- deleteAccount ----------

    @Test
    void deleteAccount_wrongPassword_keepsAccountEnabled() {
        when(passwordEncoder.matches("wrong", "encoded-password")).thenReturn(false);

        assertThatThrownBy(() -> service.deleteAccount(auth, new DeleteAccountRequest("wrong")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Password is incorrect");

        assertThat(client.isEnabled()).isTrue();
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void deleteAccount_success_softDeletesAndExpiresActiveCodes() {
        Token t1 = Token.builder().expired(false).revoked(false).build();
        when(passwordEncoder.matches("Passw0rd!", "encoded-password")).thenReturn(true);
        when(tokenRepository.findAllValidTokenByUser(1L)).thenReturn(List.of(t1));

        service.deleteAccount(auth, new DeleteAccountRequest("Passw0rd!"));

        assertThat(client.isEnabled()).isFalse();            // soft delete : la ligne reste en base
        verify(userRepository).save(client);
        verify(userRepository, never()).delete(any(User.class));
        assertThat(t1.isRevoked()).isTrue();
        verify(tokenRepository).saveAll(List.of(t1));
    }

    @Test
    void deleteAccount_withNoActiveCodes_doesNotCallSaveAll() {
        when(passwordEncoder.matches("Passw0rd!", "encoded-password")).thenReturn(true);
        when(tokenRepository.findAllValidTokenByUser(1L)).thenReturn(List.of());

        service.deleteAccount(auth, new DeleteAccountRequest("Passw0rd!"));

        verify(tokenRepository, never()).saveAll(any());
    }
}
