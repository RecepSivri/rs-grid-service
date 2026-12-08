package com.rs.gridservice.crypto;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DataEncryptionTest {

    private static final String KEY = Base64.getEncoder().encodeToString(new byte[32]);

    @BeforeEach
    void setUp() {
        DataEncryption.configure(KEY);
    }

    @AfterEach
    void tearDown() {
        // Diger testler icin test anahtarini geri yukle (src/test/resources/application.properties ile ayni).
        DataEncryption.configure("dGVzdC1rZXktMzItYnl0ZXMtbG9uZy1mb3ItdGVzdHM=");
    }

    @Test
    void roundTripsAndNeverStoresPlaintext() {
        String enc = DataEncryption.encrypt("super-secret-token");
        assertThat(enc).startsWith("enc:v1:").doesNotContain("super-secret-token");
        assertThat(DataEncryption.isEncrypted(enc)).isTrue();
        assertThat(DataEncryption.decrypt(enc)).isEqualTo("super-secret-token");
    }

    @Test
    void sameInputGivesDifferentCiphertextEachTime() {
        assertThat(DataEncryption.encrypt("x")).isNotEqualTo(DataEncryption.encrypt("x"));
    }

    @Test
    void encryptIsIdempotentAndSkipsEmpty() {
        String enc = DataEncryption.encrypt("a");
        assertThat(DataEncryption.encrypt(enc)).isEqualTo(enc);
        assertThat(DataEncryption.encrypt(null)).isNull();
        assertThat(DataEncryption.encrypt("")).isEmpty();
    }

    @Test
    void storageEncryptionAlsoProtectsValuesThatLookLikeCiphertext() {
        String stored = DataEncryption.encryptForStorage("enc:v1:user-typed");
        assertThat(stored).isNotEqualTo("enc:v1:user-typed");
        assertThat(DataEncryption.decrypt(stored)).isEqualTo("enc:v1:user-typed");
    }

    @Test
    void decryptPassesThroughLegacyPlaintext() {
        assertThat(DataEncryption.decrypt("plain-old-value")).isEqualTo("plain-old-value");
        assertThat(DataEncryption.decrypt(null)).isNull();
    }

    @Test
    void tamperedCiphertextOrWrongKeyFails() {
        String enc = DataEncryption.encrypt("secret");
        String tampered = enc.substring(0, enc.length() - 2) + (enc.endsWith("AA") ? "BB" : "AA");
        assertThatThrownBy(() -> DataEncryption.decrypt(tampered)).isInstanceOf(RuntimeException.class);
        DataEncryption.configure(Base64.getEncoder().encodeToString(new byte[]{1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23,24,25,26,27,28,29,30,31,32}));
        assertThatThrownBy(() -> DataEncryption.decrypt(enc)).isInstanceOf(RuntimeException.class);
    }

    @Test
    void rejectsKeyOfWrongLength() {
        assertThatThrownBy(() -> DataEncryption.configure(Base64.getEncoder().encodeToString(new byte[16])))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void converterEncryptsOnWriteAndDecryptsOnRead() {
        EncryptedStringConverter c = new EncryptedStringConverter();
        String db = c.convertToDatabaseColumn("tok");
        assertThat(db).startsWith("enc:v1:");
        assertThat(c.convertToEntityAttribute(db)).isEqualTo("tok");
        assertThat(c.convertToEntityAttribute(null)).isNull();
    }
}
