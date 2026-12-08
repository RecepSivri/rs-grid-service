package com.rs.gridservice.controller;

import com.rs.gridservice.dto.RequestDraftResponse;
import com.rs.gridservice.dto.RequestDraftUpsertRequest;
import com.rs.gridservice.service.RequestDraftService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Kaydedilmemis istek taslaklari (header/govde/auth ayari; gizliler maskeli, sutun duzeyinde sifreli).
 * userId, UserOwnershipFilter sayesinde JWT'deki kullaniciyla ayni olmak ZORUNDA (farkliysa 403, yoksa JWT'den eklenir).
 */
@RestController
@RequestMapping("/api/v1/projects/{projectId}/request-drafts")
@RequiredArgsConstructor
public class RequestDraftController {

    private final RequestDraftService requestDraftService;

    @GetMapping
    public ResponseEntity<List<RequestDraftResponse>> list(@PathVariable String projectId, @RequestParam String userId) {
        return ResponseEntity.ok(requestDraftService.list(projectId, userId));
    }

    @PutMapping
    public ResponseEntity<RequestDraftResponse> upsert(
            @PathVariable String projectId,
            @RequestParam String userId,
            @Valid @RequestBody RequestDraftUpsertRequest request) {
        return ResponseEntity.ok(requestDraftService.upsert(projectId, userId, request));
    }

    @DeleteMapping
    public ResponseEntity<Void> delete(
            @PathVariable String projectId,
            @RequestParam String userId,
            @RequestParam String ownerType,
            @RequestParam String ownerKey) {
        requestDraftService.delete(projectId, userId, ownerType, ownerKey);
        return ResponseEntity.noContent().build();
    }
}
