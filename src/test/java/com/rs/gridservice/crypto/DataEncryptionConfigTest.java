package com.rs.gridservice.crypto;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThatCode;

class DataEncryptionConfigTest {

    private static final String TEST_KEY = "dGVzdC1rZXktMzItYnl0ZXMtbG9uZy1mb3ItdGVzdHM=";

    @AfterEach
    void restoreKey() {
        DataEncryption.configure(TEST_KEY);
    }

    private static DataEncryptionConfig config(String key, boolean securityEnabled) {
        DataEncryptionConfig c = new DataEncryptionConfig();
        ReflectionTestUtils.setField(c, "dataKey", key);
        ReflectionTestUtils.setField(c, "securityEnabled", securityEnabled);
        return c;
    }

    @Test
    void missingKeyWithSecurityEnabledFailsStartup() {
        assertThatThrownBy(() -> config(null, true).init())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("RS_GRID_DATA_KEY");
        assertThatThrownBy(() -> config("  ", true).init())
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void missingKeyWithSecurityDisabledOnlyWarns() {
        assertThatCode(() -> config("", false).init()).doesNotThrowAnyException();
        assertThat(DataEncryption.isConfigured()).isFalse();
    }

    @Test
    void providedKeyIsConfigured() {
        DataEncryption.configure(null);
        config(TEST_KEY, true).init();
        assertThat(DataEncryption.isConfigured()).isTrue();
    }
}
