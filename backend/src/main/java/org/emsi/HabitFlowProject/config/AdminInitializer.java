package org.emsi.HabitFlowProject.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.emsi.HabitFlowProject.entity.Admin;
import org.emsi.HabitFlowProject.role.Role;
import org.emsi.HabitFlowProject.role.RoleRepository;
import org.emsi.HabitFlowProject.user.User;
import org.emsi.HabitFlowProject.user.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class AdminInitializer implements CommandLineRunner {

    private static final String ADMIN_ROLE = "ADMIN";

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    // Valeurs par défaut dans le code, surchargeables par variables d'environnement
    @Value("${app.admin.email}")
    private String adminEmail;

    @Value("${app.admin.password}")
    private String adminPassword;

    @Override
    @Transactional
    public void run(String... args) {
        var existing = userRepository.findByEmail(adminEmail);

        if (existing.isPresent()) {
            User user = existing.get();
            // Le mot de passe du code fait foi : on resynchronise s'il a changé
            if (!passwordEncoder.matches(adminPassword, user.getPassword())) {
                user.setPassword(passwordEncoder.encode(adminPassword));
                user.setAccountLocked(false);
                user.setFailedAttempts(0);
                user.setLockLevel(0);
                user.setLockedUntil(null);
                userRepository.save(user);
                log.info("Mot de passe admin resynchronisé : {}", adminEmail);
            }
            return;
        }

        Role adminRole = roleRepository.findByName(ADMIN_ROLE)
                .orElseGet(() -> roleRepository.save(Role.builder().name(ADMIN_ROLE).build()));

        Admin admin = Admin.builder()
                .firstname("Super")
                .lastname("Admin")
                .email(adminEmail)
                .password(passwordEncoder.encode(adminPassword))
                .enabled(true)
                .accountLocked(false)
                .roles(List.of(adminRole))
                .build();

        userRepository.save(admin);
        log.info("Compte admin créé : {}", adminEmail);
    }
}
