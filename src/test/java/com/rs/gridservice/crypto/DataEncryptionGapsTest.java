package com.rs.gridservice.crypto;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import javax.crypto.spec.SecretKeySpec;
import java.lang.reflect.Field;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** DataEncryption'in anahtarsiz / hatali-anahtar yollari (DataEncryptionTest'in kapsamadigi dallar). */
class DataEncryptionGapsTest {

    private static final String TEST_KEY = "dGVzdC1rZXktMzItYnl0ZXMtbG9uZy1mb3ItdGVzdHM=";

    @AfterEach
    void restoreKey() {
        DataEncryption.configure(TEST_KEY);
    }

    @Test
    void blankOrNullKeyRemovesConfiguration() {
        DataEncryption.configure(TEST_KEY);
        assertThat(DataEncryption.isConfigured()).isTrue();
        DataEncryption.configure(null);
        assertThat(DataEncryption.isConfigured()).isFalse();
        DataEncryption.configure(TEST_KEY);
        DataEncryption.configure("   ");
        assertThat(DataEncryption.isConfigured()).isFalse();
    }

    @Test
    void withoutKeyValuesAreStoredAsIs() {
        DataEncryption.configure(null);
        assertThat(DataEncryption.encryptForStorage("plain")).isEqualTo("plain");
        assertThat(DataEncryption.encrypt("plain")).isEqualTo("plain");
    }

    @Test
    void decryptingEncryptedValueWithoutKeyFails() {
        String enc = DataEncryption.encrypt("secret");
        DataEncryption.configure(null);
        assertThatThrownBy(() -> DataEncryption.decrypt(enc))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("RS_GRID_DATA_KEY");
    }

    @Test
    void rejectsNonBase64Key() {
        assertThatThrownBy(() -> DataEncryption.configure("***not base64***"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("base64");
    }

    @Test
    void rejectsTooShortCiphertext() {
        String tooShort = DataEncryption.PREFIX + Base64.getEncoder().encodeToString(new byte[5]);
        assertThatThrownBy(() -> DataEncryption.decrypt(tooShort))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("bozuk");
    }

    @Test
    void invalidKeyMaterialSurfacesAsIllegalStateOnEncrypt() throws Exception {
        Field f = DataEncryption.class.getDeclaredField("key");
        f.setAccessible(true);
        f.set(null, new SecretKeySpec(new byte[5], "AES")); // gecersiz AES anahtar uzunlugu
        assertThatThrownBy(() -> DataEncryption.encryptForStorage("x"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Sifreleme basarisiz");
    }
}
