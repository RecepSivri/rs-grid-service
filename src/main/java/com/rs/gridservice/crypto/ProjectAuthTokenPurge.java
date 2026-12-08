package com.rs.gridservice.crypto;

import jakarta.persistence.EntityManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Token'lar artik saklanmaz (bkz. JpaProjectAuthServiceImpl.saveAuth): eski surumlerden project_auth'ta kalmis
 * access/refresh token'lari (duz metin ya da sifreli) acilista siler. Ham SQL: satirlar YUKLENMEZ, bu yuzden sifre
 * cozme (anahtar yok/yanlis) bu temizligi engellemez. Idempotent; yenileme adresi (refresh_url) korunur.
 */
@Component
public class ProjectAuthTokenPurge implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ProjectAuthTokenPurge.class);

    private final EntityManager entityManager;

    public ProjectAuthTokenPurge(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        int cleared = entityManager.createNativeQuery(
                "UPDATE project_auth SET access_token = '', refresh_token = '', expires_at = NULL "
                        + "WHERE (access_token IS NOT NULL AND access_token <> '') "
                        + "OR (refresh_token IS NOT NULL AND refresh_token <> '')").executeUpdate();
        if (cleared > 0) {
            log.info("project_auth: {} kaydin saklanmis token'lari silindi", cleared);
        }
    }
}
