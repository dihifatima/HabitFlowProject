package org.emsi.HabitFlowProject.auth.google;

import org.emsi.HabitFlowProject.enumeration.AuthProvider;
import org.emsi.HabitFlowProject.auth.local.AuthTokenService;
import org.emsi.HabitFlowProject.auth.local.AuthenticationResponse;
import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.exception.AccountLockedException;
import org.emsi.HabitFlowProject.handller.BusinessErrorCodes;
import org.emsi.HabitFlowProject.role.Role;
import org.emsi.HabitFlowProject.role.RoleRepository;
import org.emsi.HabitFlowProject.exception.GoogleAuthUnavailableException;
import org.emsi.HabitFlowProject.security.BruteForceProtectionService;
import org.emsi.HabitFlowProject.user.User;
import org.emsi.HabitFlowProject.user.UserRepository;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.emsi.HabitFlowProject.exception.AccountBlockedException;
import org.emsi.HabitFlowProject.enumeration.ClientStatus;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.List;

@Service
@RequiredArgsConstructor
public class GoogleAuthService {

    private static final String CLIENT_ROLE = "CLIENT";

    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final AuthTokenService authTokenService;
    private final BruteForceProtectionService bruteForceProtectionService;
    private final GoogleIdTokenVerifier verifier;

    public AuthenticationResponse authenticate(GoogleAuthenticateRequest request) {

        GoogleIdToken idToken;
        try {
            idToken = verifier.verify(request.getIdToken());
        } catch (IllegalArgumentException ex) {
            throw new BadCredentialsException("Invalid Google token", ex);
        } catch (IOException | GeneralSecurityException e) {
            throw new GoogleAuthUnavailableException("Google verification service unreachable", e);
        }

        if (idToken == null) {
            throw new BadCredentialsException("Invalid Google token");
        }

        GoogleIdToken.Payload payload = idToken.getPayload();
        String email = payload.getEmail();
        if (email == null || email.isBlank() || !Boolean.TRUE.equals(payload.getEmailVerified())) {
            throw new BadCredentialsException("Invalid Google token");
        }
        String firstname = (String) payload.get("given_name");
        String lastname = (String) payload.get("family_name");

        User user = userRepository.findByEmail(email)
                .orElseGet(() -> createGoogleUser(email, firstname, lastname));

        if (user instanceof Client client) {
            if (client.getStatus() == ClientStatus.BLOCKED) {
                throw new AccountBlockedException("Your account has been blocked. Please contact support.");
            }
            if (client.getStatus() == ClientStatus.ARCHIVED) {
                throw new BadCredentialsException("Bad credentials");
            }
        }
        // Même contrôle que le login classique : un compte verrouillé (bruteforce
        // détecté sur le mot de passe local, par ex.) reste bloqué même via Google.
        bruteForceProtectionService.autoUnlockIfExpired(user);
        if (user.isAccountLocked()) {
            throw new AccountLockedException(
                    BusinessErrorCodes.Account_LOCKED.getDescription(),
                    user.getLockedUntil()
            );
        }
        if (!user.isEnabled()) {
            throw new DisabledException("User is disabled");
        }

        return authTokenService.issueTokens(user);
    }

    private User createGoogleUser(String email, String firstname, String lastname) {
        Role clientRole = roleRepository.findByName(CLIENT_ROLE)
                .orElseThrow(() -> new IllegalStateException("CLIENT role not found"));

        Client newClient = Client.builder()
                .firstname(firstname)
                .lastname(lastname)
                .email(email)
                .password(null)
                .accountLocked(false)
                .enabled(true)
                .provider(AuthProvider.GOOGLE)
                .build();
        newClient.setRoles(List.of(clientRole));

        return userRepository.save(newClient);
    }
}
