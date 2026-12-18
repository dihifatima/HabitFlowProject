package org.emsi.HabitFlowProject.config;

import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class FirebaseConfigTest {
    private static final String TEST_CREDENTIALS = """
            {"type":"authorized_user","client_id":"test-client",
             "client_secret":"placeholder-secret","refresh_token":"placeholder-token"}
            """;

    private final ResourceLoader resources = mock(ResourceLoader.class);
    @TempDir Path tempDirectory;

    @Test
    void disabledFirebaseDoesNotLoadCredentialsOrInitializeAnApp() throws Exception {
        try (MockedStatic<FirebaseApp> firebase = mockStatic(FirebaseApp.class)) {
            assertThat(config(false, "classpath:missing.json").firebaseApp(resources)).isNull();
            firebase.verifyNoInteractions();
        }
        verifyNoInteractions(resources);
    }

    @Test
    void reusesTheDefaultAppWithoutReadingCredentialsAgain() throws Exception {
        FirebaseApp app = mock(FirebaseApp.class);
        try (MockedStatic<FirebaseApp> firebase = mockStatic(FirebaseApp.class)) {
            firebase.when(FirebaseApp::getApps).thenReturn(List.of(app));
            firebase.when(FirebaseApp::getInstance).thenReturn(app);

            assertThat(config(true, null).firebaseApp(resources)).isSameAs(app);
        }
        verifyNoInteractions(resources);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  "})
    void enabledFirebaseRequiresACredentialsPath(String path) {
        try (MockedStatic<FirebaseApp> firebase = mockStatic(FirebaseApp.class)) {
            firebase.when(FirebaseApp::getApps).thenReturn(List.of());
            assertThatThrownBy(() -> config(true, path).firebaseApp(resources))
                    .isInstanceOf(IllegalStateException.class).hasMessageContaining("firebase.credentials-path");
        }
        verifyNoInteractions(resources);
    }

    @ParameterizedTest
    @ValueSource(strings = {"classpath:credentials.json", "file:credentials.json"})
    void loadsCredentialsFromSpringResources(String location) throws Exception {
        when(resources.getResource(location))
                .thenReturn(new ByteArrayResource(TEST_CREDENTIALS.getBytes(StandardCharsets.UTF_8)));

        assertAppInitialized(location);
    }

    @Test
    void loadsCredentialsFromAnAbsoluteFilePath() throws Exception {
        Path credentials = Files.writeString(tempDirectory.resolve("credentials.json"), TEST_CREDENTIALS);

        assertAppInitialized(credentials.toString());
        verifyNoInteractions(resources);
    }

    @Test
    void reportsAMissingClasspathResource() {
        String location = "classpath:nonexistent-firebase-credentials.json";
        when(resources.getResource(location))
                .thenReturn(new ClassPathResource("nonexistent-firebase-credentials.json"));
        try (MockedStatic<FirebaseApp> firebase = mockStatic(FirebaseApp.class)) {
            firebase.when(FirebaseApp::getApps).thenReturn(List.of());
            assertThatThrownBy(() -> config(true, location).firebaseApp(resources))
                    .isInstanceOf(IllegalStateException.class).hasMessageContaining(location);
        }
    }

    @Test
    void rejectsNonexistentAndDirectoryCredentialFiles() {
        try (MockedStatic<FirebaseApp> firebase = mockStatic(FirebaseApp.class)) {
            firebase.when(FirebaseApp::getApps).thenReturn(List.of());
            for (Path path : List.of(tempDirectory, tempDirectory.resolve("missing.json"))) {
                assertThatThrownBy(() -> config(true, path.toString()).firebaseApp(resources))
                        .isInstanceOf(IllegalStateException.class).hasMessageContaining(path.toString());
            }
            firebase.verify(() -> FirebaseApp.initializeApp(any(FirebaseOptions.class)), never());
        }
    }

    @Test
    void propagatesMalformedCredentialsWithoutInitializingAnApp() throws Exception {
        Path invalid = Files.writeString(tempDirectory.resolve("invalid.json"), "not JSON");
        try (MockedStatic<FirebaseApp> firebase = mockStatic(FirebaseApp.class)) {
            firebase.when(FirebaseApp::getApps).thenReturn(List.of());
            assertThatThrownBy(() -> config(true, invalid.toString()).firebaseApp(resources))
                    .isInstanceOf(IOException.class);
            firebase.verify(() -> FirebaseApp.initializeApp(any(FirebaseOptions.class)), never());
        }
    }

    private void assertAppInitialized(String path) throws Exception {
        FirebaseApp app = mock(FirebaseApp.class);
        try (MockedStatic<FirebaseApp> firebase = mockStatic(FirebaseApp.class)) {
            firebase.when(FirebaseApp::getApps).thenReturn(List.of());
            firebase.when(() -> FirebaseApp.initializeApp(any(FirebaseOptions.class))).thenReturn(app);

            assertThat(config(true, path).firebaseApp(resources)).isSameAs(app);
            firebase.verify(() -> FirebaseApp.initializeApp(any(FirebaseOptions.class)));
        }
    }

    private static FirebaseConfig config(boolean enabled, String path) {
        FirebaseConfig config = new FirebaseConfig();
        ReflectionTestUtils.setField(config, "firebaseEnabled", enabled);
        ReflectionTestUtils.setField(config, "credentialsPath", path);
        return config;
    }
}
