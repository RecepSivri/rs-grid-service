package com.rs.gridservice.controller;

import com.rs.gridservice.service.OrphanCleanupService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Yalniz "admin" rolu (bkz. SecurityConfig): eski surumlerden kalan yetim kayitlari sayar/siler. Varsayilan dryRun=true. */
@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
public class AdminMaintenanceController {

    private final OrphanCleanupService orphanCleanupService;

    @PostMapping("/orphans/sweep")
    public ResponseEntity<Map<String, Long>> sweepOrphans(@RequestParam(defaultValue = "true") boolean dryRun) {
        return ResponseEntity.ok(orphanCleanupService.sweep(dryRun));
    }
}
