package com.rs.gridservice.service;

import com.rs.gridservice.entity.ProjectEntity;
import com.rs.gridservice.repository.CollectionItemRepository;
import com.rs.gridservice.repository.EnvRepository;
import com.rs.gridservice.repository.PageFieldRepository;
import com.rs.gridservice.repository.PageRepository;
import com.rs.gridservice.repository.ProjectAuthRepository;
import com.rs.gridservice.repository.ProjectRepository;
import com.rs.gridservice.repository.RegressionSuiteItemRepository;
import com.rs.gridservice.repository.RequestDraftRepository;
import com.rs.gridservice.repository.TestRunItemRepository;
import com.rs.gridservice.repository.TestRunRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Bir projenin (ve bir kullanicinin) TUM alt kayitlarini tek islemde (transaction) siler. Veritabaninda yabanci
 * anahtar yok (ddl-auto=update), bu yuzden zincir acik silmelerle kurulur; sira cocuktan ebeveyne dogrudur ve
 * herhangi bir adim hata verirse hepsi geri alinir -- yari silinmis (yetim kayit birakan) bir proje olmaz.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProjectCascadeService {

    private final ProjectRepository projectRepository;
    private final PageRepository pageRepository;
    private final PageFieldRepository pageFieldRepository;
    private final CollectionItemRepository collectionItemRepository;
    private final ProjectAuthRepository projectAuthRepository;
    private final RegressionSuiteItemRepository regressionSuiteItemRepository;
    private final TestRunRepository testRunRepository;
    private final TestRunItemRepository testRunItemRepository;
    private final RequestDraftRepository requestDraftRepository;
    private final EnvRepository envRepository;

    /** Projeyi ve altindaki her seyi (sayfalar, alanlar, koleksiyon, token'lar, regresyon/test kosulari, taslaklar) siler. */
    @Transactional
    public void purgeProject(String projectId) {
        testRunItemRepository.deleteAllByProjectId(projectId);
        testRunRepository.deleteAllByProjectId(projectId);
        regressionSuiteItemRepository.deleteAllByProjectId(projectId);
        List<String> pageIds = pageRepository.findIdsByProjectId(projectId);
        if (!pageIds.isEmpty()) {
            pageFieldRepository.deleteAllByPageIdIn(pageIds);
        }
        requestDraftRepository.deleteAllByProjectId(projectId);
        pageRepository.deleteAllByProjectId(projectId);
        collectionItemRepository.deleteAllByProjectId(projectId);
        projectAuthRepository.deleteAllByProjectId(projectId);
        projectRepository.deleteByIdBulk(projectId);
        log.info("Proje ve tum alt kayitlari silindi: id={}, sayfaSayisi={}", projectId, pageIds.size());
    }

    /**
     * Kullaniciya ait her seyi siler: projeleri (alt kayitlariyla), kalan sayfalari, ortamlari (env) ve istek taslaklarini.
     * Keycloak kullanicisi bundan SONRA silinir (bkz. KeycloakUserServiceImpl.deleteUser): Keycloak hata verirse
     * kullanici durur ama verisiz kalir, tekrar denemek guvenlidir; tersi sirada sahipsiz veri kalirdi.
     */
    @Transactional
    public void purgeUser(String userId) {
        for (ProjectEntity project : projectRepository.findByUserId(userId)) {
            purgeProject(project.getId());
        }
        List<String> strayPageIds = pageRepository.findIdsByUserId(userId);
        if (!strayPageIds.isEmpty()) {
            pageFieldRepository.deleteAllByPageIdIn(strayPageIds);
            pageRepository.deleteAllByUserId(userId);
        }
        envRepository.deleteAllByUserId(userId);
        requestDraftRepository.deleteAllByUserId(userId);
        projectRepository.deleteAllByUserId(userId);
        log.info("Kullanicinin tum uygulama verisi silindi: userId={}", userId);
    }
}
