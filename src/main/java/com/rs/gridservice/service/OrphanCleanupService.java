package com.rs.gridservice.service;

import com.rs.gridservice.repository.CollectionItemRepository;
import com.rs.gridservice.repository.PageFieldRepository;
import com.rs.gridservice.repository.PageRepository;
import com.rs.gridservice.repository.ProjectAuthRepository;
import com.rs.gridservice.repository.RegressionSuiteItemRepository;
import com.rs.gridservice.repository.RequestDraftRepository;
import com.rs.gridservice.repository.TestRunItemRepository;
import com.rs.gridservice.repository.TestRunRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Eski surumlerden kalan yetim kayitlari (sahibi olan proje/sayfa artik yok) sayar ya da siler. Cascade eklenmeden
 * once silinen projeler cocuk satirlarini (token'lar dahil) birakmisti. dryRun=true yalnizca sayar -- once onu
 * calistirip sayilari gorun. Yalniz bu veritabanindaki iliskilere bakar; Keycloak'ta artik olmayan kullanicilarin
 * env/taslaklari bu taramanin kapsami disindadir.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrphanCleanupService {

    private final PageRepository pageRepository;
    private final PageFieldRepository pageFieldRepository;
    private final CollectionItemRepository collectionItemRepository;
    private final ProjectAuthRepository projectAuthRepository;
    private final RegressionSuiteItemRepository regressionSuiteItemRepository;
    private final TestRunRepository testRunRepository;
    private final TestRunItemRepository testRunItemRepository;
    private final RequestDraftRepository requestDraftRepository;

    /** @return tablo adi -> yetim satir sayisi (dryRun'da bulunan, aksi halde silinen). */
    @Transactional
    public Map<String, Long> sweep(boolean dryRun) {
        Map<String, Long> result = new LinkedHashMap<>();
        if (dryRun) {
            result.put("page", pageRepository.countOrphaned());
            result.put("page_field", pageFieldRepository.countOrphaned());
            result.put("collection_item", collectionItemRepository.countOrphaned());
            result.put("project_auth", projectAuthRepository.countOrphaned());
            result.put("regression_suite_item", regressionSuiteItemRepository.countOrphaned());
            result.put("test_run", testRunRepository.countOrphaned());
            result.put("test_run_item", testRunItemRepository.countOrphaned());
            result.put("request_draft", requestDraftRepository.countOrphanedByProject() + requestDraftRepository.countOrphanedByPage());
            return result;
        }
        // Sira: once cocuklarin cocuklari, sonra dogrudan proje cocuklari -- sayfalar silinmeden alan/regresyon/taslak
        // yetimleri bulunabilsin diye sayfa EN SON.
        result.put("test_run_item", (long) testRunItemRepository.deleteOrphaned());
        result.put("test_run", (long) testRunRepository.deleteOrphaned());
        result.put("test_run_item_after", (long) testRunItemRepository.deleteOrphaned());
        result.put("regression_suite_item", (long) regressionSuiteItemRepository.deleteOrphaned());
        result.put("request_draft", (long) requestDraftRepository.deleteOrphanedByProject() + requestDraftRepository.deleteOrphanedByPage());
        result.put("collection_item", (long) collectionItemRepository.deleteOrphaned());
        result.put("project_auth", (long) projectAuthRepository.deleteOrphaned());
        result.put("page", (long) pageRepository.deleteOrphaned());
        result.put("page_field", (long) pageFieldRepository.deleteOrphaned());
        log.info("Yetim kayit taramasi (silme): {}", result);
        return result;
    }
}
