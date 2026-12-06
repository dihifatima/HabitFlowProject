package org.emsi.HabitFlowProject.configuration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TokenEncryptionConfigTest {

    private static final String KEY_A = Base64.getEncoder().encodeToString("0123456789abcdef0123456789abcdef".getBytes());
    private static final String KEY_B = Base64.getEncoder().encodeToString("ABCDEFGHIJKLMNOPQRSTUVWXYZ012345".getBytes());

    private TokenEncryptionConfig config;

    private static TokenEncryptionConfig configWithKey(String key) {
        TokenEncryptionConfig c = new TokenEncryptionConfig();
        ReflectionTestUtils.setField(c, "secretKey", key);
        return c;
    }

    @BeforeEach
    void setUp() {
        config = configWithKey(KEY_A);
    }

    @AfterEach
    void resetStaticConverterState() {
        new TokenAttributeConverter().setTokenEncryptionConfig(null);
    }

    // ---------- TokenEncryptionConfig ----------

    @Test
    void encryptThenDecrypt_returnsOriginalText() {
        String plain = "gho_16C7e42F292c6912E7710c838347Ae178B4a";

        String encrypted = config.encrypt(plain);

        assertThat(encrypted).isNotEqualTo(plain).doesNotContain(plain);
        assertThat(config.decrypt(encrypted)).isEqualTo(plain);
    }

    @Test
    void roundTrip_supportsUnicodeAndEmptyText() {
        assertThat(config.decrypt(config.encrypt("é à ç — 日本語 🔐"))).isEqualTo("é à ç — 日本語 🔐");
        assertThat(config.decrypt(config.encrypt(""))).isEmpty();
    }

    @Test
    void encrypt_usesRandomIv_soSamePlainTextGivesDifferentCiphertexts() {
        String first = config.encrypt("same-secret");
        String second = config.encrypt("same-secret");

        assertThat(first).isNotEqualTo(second);
        assertThat(config.decrypt(first)).isEqualTo(config.decrypt(second)).isEqualTo("same-secret");
    }

    @Test
    void nullIsPassedThrough() {
        assertThat(config.encrypt(null)).isNull();
        assertThat(config.decrypt(null)).isNull();
    }

    @Test
    void decrypt_withAnotherKey_fails() {
        String encrypted = config.encrypt("secret");

        assertThatThrownBy(() -> configWithKey(KEY_B).decrypt(encrypted))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Failed to decrypt token");
    }

    @Test
    void decrypt_tamperedCiphertext_isDetectedByGcmTag() {
        byte[] raw = Base64.getDecoder().decode(config.encrypt("secret"));
        raw[raw.length - 1] ^= 0x01;                       // on casse un bit du tag d'authentification
        String tampered = Base64.getEncoder().encodeToString(raw);

        assertThatThrownBy(() -> config.decrypt(tampered)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void decrypt_notBase64OrTooShort_fails() {
        assertThatThrownBy(() -> config.decrypt("%%% not base64 %%%")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> config.decrypt(Base64.getEncoder().encodeToString(new byte[]{1, 2, 3})))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void invalidKeyLength_failsToEncrypt() {
        TokenEncryptionConfig badKey = configWithKey(Base64.getEncoder().encodeToString("too-short".getBytes()));

        assertThatThrownBy(() -> badKey.encrypt("secret"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Failed to encrypt token");
    }

    @Test
    void keyWithSurroundingWhitespace_isTrimmed() {
        TokenEncryptionConfig padded = configWithKey("  " + KEY_A + "\n");

        assertThat(padded.decrypt(config.encrypt("secret"))).isEqualTo("secret");
    }

    // ---------- TokenAttributeConverter ----------

    @Test
    void converter_encryptsForDatabaseAndDecryptsForEntity() {
        TokenAttributeConverter converter = new TokenAttributeConverter();
        converter.setTokenEncryptionConfig(config);

        String dbValue = converter.convertToDatabaseColumn("ghp_token");

        assertThat(dbValue).isNotEqualTo("ghp_token");
        assertThat(converter.convertToEntityAttribute(dbValue)).isEqualTo("ghp_token");
    }

    @Test
    void converter_handlesNullsWithoutTouchingTheCipher() {
        TokenAttributeConverter converter = new TokenAttributeConverter();
        // aucune config injectée (statique à null) : doit quand même renvoyer null sans NPE
        converter.setTokenEncryptionConfig(null);

        assertThat(converter.convertToDatabaseColumn(null)).isNull();
        assertThat(converter.convertToEntityAttribute(null)).isNull();
    }
}
