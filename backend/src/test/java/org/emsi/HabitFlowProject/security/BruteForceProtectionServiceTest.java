package org.emsi.HabitFlowProject.security;

import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.testutil.TestData;
import org.emsi.HabitFlowProject.user.User;
import org.emsi.HabitFlowProject.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Grille testée : 3 échecs -> 5 min, 6 -> 10 min, 9 -> 20 min, 12 -> 1 h,
 * puis 15, 18, 21... -> 1 h (plafond, un nouveau verrouillage tous les 3 échecs).
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BruteForceProtectionServiceTest {

    private static final String EMAIL = "fatima@emsi.ma";

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private BruteForceProtectionService service;

    private Client user;

    @BeforeEach
    void setUp() {
        user = TestData.client(1L, EMAIL);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
    }

    // ---------- onAuthenticationFailure ----------

    @Test
    void failure_unknownEmail_doesNothing() {
        when(userRepository.findByEmail("ghost@emsi.ma")).thenReturn(Optional.empty());

        service.onAuthenticationFailure("ghost@emsi.ma");

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void failure_incrementsCounterAndPersists() {
        user.setFailedAttempts(0);

        service.onAuthenticationFailure(EMAIL);

        assertThat(user.getFailedAttempts()).isEqualTo(1);
        verify(userRepository).save(user);
    }

    @ParameterizedTest(name = "{0} échecs déjà enregistrés -> le suivant ne verrouille pas")
    @CsvSource({"0", "1", "3", "4", "6", "7", "9", "10", "12", "13"})
    void failure_betweenThresholds_doesNotLock(int previousAttempts) {
        user.setFailedAttempts(previousAttempts);

        service.onAuthenticationFailure(EMAIL);

        assertThat(user.getFailedAttempts()).isEqualTo(previousAttempts + 1);
        assertThat(user.isAccountLocked()).isFalse();
        assertThat(user.getLockedUntil()).isNull();
        assertThat(user.getLockLevel()).isZero();
    }

    @ParameterizedTest(name = "{0} échecs déjà enregistrés -> verrouillage de {1} min (niveau {2})")
    @CsvSource({
            "2,  5,  1",   // 3e échec
            "5,  10, 2",   // 6e échec
            "8,  20, 3",   // 9e échec
            "11, 60, 4",   // 12e échec
            "14, 60, 4",   // 15e échec : plafond, nouveau verrouillage d'1 h
            "17, 60, 4"    // 18e échec
    })
    void failure_crossingThreshold_locksForExpectedDuration(int previousAttempts, long expectedMinutes, int expectedLevel) {
        user.setFailedAttempts(previousAttempts);

        LocalDateTime before = LocalDateTime.now();
        service.onAuthenticationFailure(EMAIL);
        LocalDateTime after = LocalDateTime.now();

        assertThat(user.isAccountLocked()).isTrue();
        assertThat(user.getLockLevel()).isEqualTo(expectedLevel);
        assertThat(user.getLockedUntil()).isBetween(before.plusMinutes(expectedMinutes), after.plusMinutes(expectedMinutes));
        verify(userRepository).save(user);
    }

    @Test
    void failure_afterThreshold_doesNotExtendCurrentLock() {
        // 4e échec alors que le verrou du palier 3 est déjà posé : on ne le prolonge pas
        LocalDateTime currentLock = LocalDateTime.now().plusMinutes(2);
        user.setFailedAttempts(3);
        user.setAccountLocked(true);
        user.setLockLevel(1);
        user.setLockedUntil(currentLock);

        service.onAuthenticationFailure(EMAIL);

        assertThat(user.getFailedAttempts()).isEqualTo(4);
        assertThat(user.getLockedUntil()).isEqualTo(currentLock);
        assertThat(user.getLockLevel()).isEqualTo(1);
    }

    // ---------- onAuthenticationSuccess ----------

    @Test
    void success_resetsCounterAndUnlocks() {
        user.setFailedAttempts(5);
        user.setLockLevel(2);
        user.setAccountLocked(true);
        user.setLockedUntil(LocalDateTime.now().plusMinutes(3));

        service.onAuthenticationSuccess(user);

        assertThat(user.getFailedAttempts()).isZero();
        assertThat(user.getLockLevel()).isZero();
        assertThat(user.isAccountLocked()).isFalse();
        assertThat(user.getLockedUntil()).isNull();
        verify(userRepository).save(user);
    }

    @Test
    void success_onCleanAccount_doesNotHitTheDatabase() {
        service.onAuthenticationSuccess(user);

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void success_withFailuresButNotLocked_resetsCounter() {
        user.setFailedAttempts(2);

        service.onAuthenticationSuccess(user);

        assertThat(user.getFailedAttempts()).isZero();
        verify(userRepository).save(user);
    }

    // ---------- autoUnlockIfExpired ----------

    @Test
    void autoUnlock_whenLockExpired_unlocksAndPersists() {
        user.setAccountLocked(true);
        user.setLockedUntil(LocalDateTime.now().minusSeconds(1));

        service.autoUnlockIfExpired(user);

        assertThat(user.isAccountLocked()).isFalse();
        verify(userRepository).save(user);
    }

    @Test
    void autoUnlock_whenLockStillActive_keepsLock() {
        user.setAccountLocked(true);
        user.setLockedUntil(LocalDateTime.now().plusMinutes(1));

        service.autoUnlockIfExpired(user);

        assertThat(user.isAccountLocked()).isTrue();
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void autoUnlock_whenLockedWithoutDeadline_keepsLock() {
        user.setAccountLocked(true);
        user.setLockedUntil(null);

        service.autoUnlockIfExpired(user);

        assertThat(user.isAccountLocked()).isTrue();
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void autoUnlock_whenNotLocked_doesNothing() {
        service.autoUnlockIfExpired(user);

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void autoUnlock_keepsFailureCounter_soNextFailuresStillCount() {
        // Le compteur ne retombe à zéro QUE sur un login réussi (cf. Javadoc du service)
        user.setFailedAttempts(3);
        user.setLockLevel(1);
        user.setAccountLocked(true);
        user.setLockedUntil(LocalDateTime.now().minusMinutes(1));

        service.autoUnlockIfExpired(user);

        assertThat(user.getFailedAttempts()).isEqualTo(3);
        assertThat(user.getLockLevel()).isEqualTo(1);
    }
}
