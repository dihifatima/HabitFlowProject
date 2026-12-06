package org.emsi.HabitFlowProject.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TokenHasherTest {

    @Test
    void hash_matchesKnownSha256Vector() {
        // SHA-256("abc") = ba7816bf...f20015ad, encodé en Base64
        assertThat(TokenHasher.hash("abc")).isEqualTo("ungWv48Bz+pBQUDeXa4iI7ADYaOWF3qctBD/YfIAFa0=");
    }

    @Test
    void hash_isDeterministic() {
        assertThat(TokenHasher.hash("same-token")).isEqualTo(TokenHasher.hash("same-token"));
    }

    @Test
    void hash_differsForDifferentInputs() {
        assertThat(TokenHasher.hash("token-a")).isNotEqualTo(TokenHasher.hash("token-b"));
    }

    @Test
    void hash_neverReturnsTheRawToken() {
        String raw = "eyJhbGciOiJIUzI1NiJ9.payload.signature";
        assertThat(TokenHasher.hash(raw)).isNotEqualTo(raw).doesNotContain(raw);
    }

    @Test
    void hash_hasFixedLengthOf44Base64Chars() {
        // 32 octets SHA-256 -> 44 caractères en Base64 (avec padding), quelle que soit la taille de l'entrée
        assertThat(TokenHasher.hash("a")).hasSize(44);
        assertThat(TokenHasher.hash("a".repeat(5000))).hasSize(44);
    }
}
