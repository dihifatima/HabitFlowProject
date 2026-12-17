package org.emsi.HabitFlowProject.security;

import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.testutil.TestData;
import org.emsi.HabitFlowProject.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;

@ExtendWith(MockitoExtension.class)
class UserDetailsServiceImplTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private BruteForceProtectionService bruteForceProtectionService;

    @InjectMocks
    private UserDetailsServiceImpl service;

    @Test
    void loadUserByUsername_existingUser_returnsItAfterTryingAutoUnlock() {
        Client user = TestData.client(1L, "fatima@emsi.ma");
        when(userRepository.findByEmail("fatima@emsi.ma")).thenReturn(Optional.of(user));

        UserDetails details = service.loadUserByUsername("fatima@emsi.ma");

        assertThat(details).isSameAs(user);
        verify(bruteForceProtectionService).autoUnlockIfExpired(user);
    }

    @Test
    void loadUserByUsername_unknownEmail_throwsUsernameNotFound() {
        when(userRepository.findByEmail("ghost@emsi.ma")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.loadUserByUsername("ghost@emsi.ma"))
                .isInstanceOf(UsernameNotFoundException.class);

        verify(bruteForceProtectionService, never()).autoUnlockIfExpired(any());
    }
}
