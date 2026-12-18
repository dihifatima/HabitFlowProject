package org.emsi.HabitFlowProject.config;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

@Slf4j
@Configuration
public class FirebaseConfig {

    @Value("${firebase.enabled:true}")
    private boolean firebaseEnabled;

    @Value("${firebase.credentials-path:}")
    private String credentialsPath;

    @Bean
    public FirebaseApp firebaseApp(ResourceLoader resourceLoader) throws IOException {
        if (!firebaseEnabled) {
            log.info("Firebase désactivé (firebase.enabled=false)");
            return null;
        }

        if (!FirebaseApp.getApps().isEmpty()) {
            return FirebaseApp.getInstance();
        }

        if (credentialsPath == null || credentialsPath.isBlank()) {
            throw new IllegalStateException("La propriété firebase.credentials-path est obligatoire lorsque firebase.enabled=true");
        }

        InputStream credentialsStream;
        if (credentialsPath.startsWith("classpath:") || credentialsPath.startsWith("file:")) {
            Resource resource = resourceLoader.getResource(credentialsPath);
            if (!resource.exists()) {
                throw new IllegalStateException("Ressource Firebase introuvable : " + credentialsPath);
            }
            credentialsStream = resource.getInputStream();
        } else {
            Path filePath = Path.of(credentialsPath);
            if (!Files.exists(filePath) || !Files.isRegularFile(filePath)) {
                throw new IllegalStateException("Fichier de credentials Firebase introuvable : " + filePath.toAbsolutePath());
            }
            credentialsStream = Files.newInputStream(filePath);
        }

        try (InputStream stream = credentialsStream) {
            FirebaseOptions options = FirebaseOptions.builder()
                    .setCredentials(GoogleCredentials.fromStream(stream))
                    .build();

            FirebaseApp app = FirebaseApp.initializeApp(options);
            log.info("FirebaseApp initialisé avec succès depuis {}", credentialsPath);
            return app;
        }
    }
}