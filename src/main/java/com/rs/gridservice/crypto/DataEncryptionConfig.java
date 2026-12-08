package com.rs.gridservice.crypto;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

/**
 * Acilista sifreleme anahtarini kurar. Guvenlik acikken (uretim) anahtar ZORUNLUDUR: yoksa uygulama baslamaz,
 * yoksa token'lar sessizce duz metin kalirdi. Anahtar uretmek icin: openssl rand -base64 32
 */
@Configuration
public class DataEncryptionConfig {

    private static final Logger log = LoggerFactory.getLogger(DataEncryptionConfig.class);

    @Value("${rs-grid.data-key:}")
    private String dataKey;

    @Value("${rs-grid.security.enabled:true}")
    private boolean securityEnabled;

    @PostConstruct
    void init() {
        if ((dataKey == null || dataKey.isBlank()) && securityEnabled) {
            throw new IllegalStateException("RS_GRID_DATA_KEY tanimli degil. Token'lar sifreli saklanir; anahtar uretin: "
                    + "openssl rand -base64 32  ve RS_GRID_DATA_KEY olarak verin.");
        }
        DataEncryption.configure(dataKey);
        if (!DataEncryption.isConfigured()) {
            log.warn("RS_GRID_DATA_KEY yok (guvenlik kapali): hassas sutunlar SIFRELENMEDEN saklanacak");
        }
    }
}
