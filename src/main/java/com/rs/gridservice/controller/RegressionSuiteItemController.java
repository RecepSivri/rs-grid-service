package com.rs.gridservice.controller;

import com.rs.gridservice.dto.RegressionSuiteItemResponse;
import com.rs.gridservice.dto.RegressionSuiteItemUpsertRequest;
import com.rs.gridservice.service.RegressionSuiteItemService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Bir projenin Regresyon Testi listesini yonetir. Tekil satir CRUD'u yok --
 * GET tum listeyi (sirali) getirir, PUT tum listeyi (ekleme/cikarma/yeniden
 * siralama dahil) tek seferde bastan yazar (bkz.
 * JpaRegressionSuiteItemServiceImpl.replaceItems). Bu path "/api/v1/projects/**"
 * ile de eslesir ama test-management gerektirir (project-management DEGIL), bu
 * yuzden SecurityConfig'te o genel kuraldan DAHA SPESIFIK, ONCE tanimlanmis
 * kendi kurali var (bkz. yorum orada).
 */
@RestController
@RequestMapping("/api/v1/projects/{projectId}/regression-suite-items")
@RequiredArgsConstructor
public class RegressionSuiteItemController {

    private final RegressionSuiteItemService regressionSuiteItemService;

    @GetMapping
    public ResponseEntity<List<RegressionSuiteItemResponse>> getItems(
            @PathVariable String projectId,
            @RequestParam String userId) {
        return ResponseEntity.ok(regressionSuiteItemService.getItems(projectId, userId));
    }

    @PutMapping
    public ResponseEntity<List<RegressionSuiteItemResponse>> replaceItems(
            @PathVariable String projectId,
            @RequestParam String userId,
            @Valid @RequestBody List<RegressionSuiteItemUpsertRequest> items) {
        return ResponseEntity.ok(regressionSuiteItemService.replaceItems(projectId, userId, items));
    }
}
