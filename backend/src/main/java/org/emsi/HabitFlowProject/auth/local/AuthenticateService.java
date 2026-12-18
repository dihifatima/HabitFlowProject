package org.emsi.HabitFlowProject.auth.local;

import org.emsi.HabitFlowProject.email.EmailService;
import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.enumeration.ClientStatus;
import org.emsi.HabitFlowProject.exception.*;
import org.emsi.HabitFlowProject.exception.*;
import org.emsi.HabitFlowProject.role.Role;
import org.emsi.HabitFlowProject.role.RoleRepository;
import org.emsi.HabitFlowProject.security.BruteForceProtectionService;
import org.emsi.HabitFlowProject.user.Token;
import org.emsi.HabitFlowProject.user.TokenRepository;
import org.emsi.HabitFlowProject.user.User;
import org.emsi.HabitFlowProject.user.UserRepository;
import jakarta.mail.MessagingException;
import lombok.RequiredArgsConstructor;
import org.emsi.HabitFlowProject.handller.BusinessErrorCodes;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AuthenticateService {

    private static final String CLIENT_ROLE = "CLIENT";

    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenRepository tokenRepository;                   // codes activation / reset uniquement
    private final AuthTokenService authTokenService;                 // access/refresh tokens
    private final BruteForceProtectionService bruteForceProtectionService; // anti brute-force login
    private final EmailService emailService;
    private final AuthenticationManager authenticationManager;

    @Transactional(rollbackFor = MessagingException.class)
    public MessageResponse register(RegistrationRequest request) throws MessagingException {
        if (userRepository.findByEmail(request.getEmail()).isPresent()) {
            throw new EmailAlreadyExistsException(request.getEmail());
        }

        Role clientRole = roleRepository.findByName(CLIENT_ROLE)
                .orElseThrow(() -> new RoleNotFoundException(CLIENT_ROLE));

        Client client = Client.builder()
                .firstname(request.getFirstname())
                .lastname(request.getLastname())
                .email(request.getEmail())
                .password(passwordEncoder.encode(request.getPassword()))
                .accountLocked(false)
                .enabled(false)
                .build();
        client.setRoles(List.of(clientRole));

        userRepository.save(client);
        emailService.sendValidationEmail(client);

        return new MessageResponse("Registration successful . Please check your email to activate your account  .");
    }

    @Transactional
    public void deleteAllUsers() {
        tokenRepository.deleteAll();
        authTokenService.deleteAll();
        userRepository.deleteAll();
    }

    /**
     * Si le compte est verrouillé (accountLocked=true), authenticationManager.authenticate()
     * lève LockedException AVANT même de vérifier le mot de passe (contrôle Spring Security
     * standard) -> gérée telle quelle par le GlobalExceptionHandler existant, rien à changer ici.
     * Seul le cas "mauvais mot de passe" (BadCredentialsException) doit déclencher le compteur.
     */
    public AuthenticationResponse authenticate(AuthenticateRequest request) {
        User user = userRepository.findByEmail(request.getEmail()).orElse(null);

        if (user != null) {
            if (user instanceof Client client) {
                if (client.getStatus() == ClientStatus.BLOCKED) {
                    throw new AccountBlockedException("Your account has been blocked. Please contact support.");
                }
                if (client.getStatus() == ClientStatus.ARCHIVED) {
                    // On ne révèle pas que le compte existe
                    throw new BadCredentialsException("Bad credentials");
                }
            }

            bruteForceProtectionService.autoUnlockIfExpired(user);
            if (user.isAccountLocked()) {
                throw new AccountLockedException(
                        BusinessErrorCodes.Account_LOCKED.getDescription(),
                        user.getLockedUntil()
                );
            }
        }

        Authentication auth;
        try {
            auth = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.getEmail(), request.getPassword())
            );
        } catch (BadCredentialsException ex) {
            bruteForceProtectionService.onAuthenticationFailure(request.getEmail());
            throw ex;
        }

        var authenticatedUser = (User) auth.getPrincipal();
        bruteForceProtectionService.onAuthenticationSuccess(authenticatedUser);

        return authTokenService.issueTokens(authenticatedUser);
    }

    public AuthenticationResponse refreshToken(RefreshTokenRequest request) {
        return authTokenService.refresh(request);
    }

    @Transactional(rollbackFor = MessagingException.class, noRollbackFor = TokenExpiredException.class)
    public void activateAccount(String token) throws MessagingException {
        Token savedToken = tokenRepository.findByToken(token)
                .orElseThrow(() -> new InvalidTokenException("Invalid activation token"));

        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        if (now.isAfter(savedToken.getExpiredAt())) {
            emailService.sendValidationEmail(savedToken.getUser());
            throw new TokenExpiredException("Activation token has expired. A new token has been sent!");
        }

        var user = userRepository.findById(savedToken.getUser().getId())
                .orElseThrow(() -> new InvalidTokenException("User not found for this token"));

        user.setEnabled(true);
        userRepository.save(user);
        savedToken.setValidateAt(now);
        tokenRepository.save(savedToken);
    }

    public MessageResponse logout(String rawRefreshToken) {
        return authTokenService.logout(rawRefreshToken);
    }

    public UserResponse getCurrentUser(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new UserNotAuthenticatedException("User is not authenticated");
        }

        User user = (User) authentication.getPrincipal();
        List<String> roles = user.getRoles().stream().map(Role::getName).toList();

        return UserResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .roles(roles)
                .build();
    }

    @Transactional(rollbackFor = MessagingException.class)
    public MessageResponse forgotPassword(ForgotPasswordRequest request) throws MessagingException {
        var userOptional = userRepository.findByEmail(request.getEmail());
        MessageResponse genericResponse = new MessageResponse("If this email exists, a reset code has been sent");

        if (userOptional.isEmpty()) {
            return genericResponse;
        }

        User user = userOptional.get();
        String resetCode = emailService.generateActiveCode(6);
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());

        Token resetToken = Token.builder()
                .token(resetCode)
                .createAt(now)
                .expiredAt(now.plusMinutes(15))
                .expired(false)
                .revoked(false)
                .user(user)
                .build();
        tokenRepository.save(resetToken);

        emailService.sendPasswordResetEmail(user, resetCode);

        return genericResponse;
    }

    @Transactional
    public MessageResponse resetPassword(ResetPasswordRequest request) {
        Token savedToken = tokenRepository.findByToken(request.getToken())
                .orElseThrow(() -> new InvalidTokenException("Invalid reset code"));

        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        if (savedToken.getExpiredAt().isBefore(now)) {
            throw new TokenExpiredException("Reset code has expired. Please request a new one.");
        }

        if (savedToken.isRevoked() || savedToken.getValidateAt() != null) {
            throw new TokenAlreadyUsedException("This reset code has already been used");
        }

        User user = userRepository.findById(savedToken.getUser().getId())
                .orElseThrow(() -> new InvalidTokenException("User not found for this token"));

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);

        savedToken.setValidateAt(now);
        savedToken.setRevoked(true);
        tokenRepository.save(savedToken);

        // Sécurité : un changement de mot de passe invalide TOUTES les sessions actives
        authTokenService.revokeAllRefreshTokens(user);

        return new MessageResponse("Password reset successful");
    }
}
