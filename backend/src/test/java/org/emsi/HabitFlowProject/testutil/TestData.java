package org.emsi.HabitFlowProject.testutil;

import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.role.Role;
import org.emsi.HabitFlowProject.security.JwtService;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

/**
 * Fabriques d'objets partagées par les tests unitaires (aucun accès base de données).
 */
public final class TestData {

    /** Clé HMAC de 32 octets (256 bits) encodée en Base64, comme attendu par JwtService. */
    public static final String SECRET_B64 = Base64.getEncoder()
            .encodeToString("0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));

    /** Autre clé, pour simuler un token signé par un tiers. */
    public static final String OTHER_SECRET_B64 = Base64.getEncoder()
            .encodeToString("ABCDEFGHIJKLMNOPQRSTUVWXYZ012345".getBytes(StandardCharsets.UTF_8));

    private TestData() {
    }

    public static Role role(String name) {
        return Role.builder().name(name).build();
    }

    public static Client client(Long id, String email) {
        return Client.builder()
                .id(id)
                .firstname("Fatima")
                .lastname("Dihi")
                .email(email)
                .password("encoded-password")
                .enabled(true)
                .accountLocked(false)
                .roles(List.of(role("CLIENT")))
                .build();
    }

    public static JwtService jwtService(long accessExpirationMs, long refreshExpirationMs) {
        return jwtService(SECRET_B64, accessExpirationMs, refreshExpirationMs);
    }

    public static JwtService jwtService(String secretB64, long accessExpirationMs, long refreshExpirationMs) {
        JwtService service = new JwtService();
        ReflectionTestUtils.setField(service, "secretKey", secretB64);
        ReflectionTestUtils.setField(service, "accessTokenExpiration", accessExpirationMs);
        ReflectionTestUtils.setField(service, "refreshTokenExpiration", refreshExpirationMs);
        return service;
    }
}
