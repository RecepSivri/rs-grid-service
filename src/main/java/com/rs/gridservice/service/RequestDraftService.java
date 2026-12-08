package com.rs.gridservice.service;

import com.rs.gridservice.dto.RequestDraftResponse;
import com.rs.gridservice.dto.RequestDraftUpsertRequest;
import com.rs.gridservice.entity.RequestDraftEntity;
import com.rs.gridservice.exception.DraftConflictException;
import com.rs.gridservice.exception.InvalidCollectionException;
import com.rs.gridservice.exception.ResourceNotFoundException;
import com.rs.gridservice.repository.PageRepository;
import com.rs.gridservice.repository.ProjectRepository;
import com.rs.gridservice.repository.RequestDraftRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Kullanicinin bir projedeki kaydedilmemis istek taslaklari. Her islem projenin gercekten userId'ye ait oldugunu dogrular
 * (baskasinin projesi "bulunamadi" gibi davranir); userId her zaman JWT'den gelir (bkz. UserOwnershipFilter).
 * Gizli degerler yazilmadan once maskelenir (RequestDraftSanitizer).
 */
@Service
@RequiredArgsConstructor
public class RequestDraftService {

    public static final int MAX_PAYLOAD_CHARS = 200_000;
    public static final int MAX_DRAFTS_PER_PROJECT = 50;

    private final RequestDraftRepository requestDraftRepository;
    private final ProjectRepository projectRepository;
    private final PageRepository pageRepository;
    private final RequestDraftSanitizer sanitizer;

    @Transactional(readOnly = true)
    public List<RequestDraftResponse> list(String projectId, String userId) {
        requireOwnedProject(projectId, userId);
        return requestDraftRepository.findByProjectIdAndUserId(projectId, userId).stream().map(this::toResponse).toList();
    }

    @Transactional
    public RequestDraftResponse upsert(String projectId, String userId, RequestDraftUpsertRequest request) {
        requireOwnedProject(projectId, userId);
        String ownerType = normalizeOwnerType(request.getOwnerType());
        String ownerKey = request.getOwnerKey().trim();
        if (ownerKey.isEmpty()) {
            throw new InvalidCollectionException("ownerKey bos olamaz");
        }
        if (request.getPayload().length() > MAX_PAYLOAD_CHARS) {
            throw new InvalidCollectionException("Taslak cok buyuk (en fazla " + MAX_PAYLOAD_CHARS + " karakter)");
        }
        if (RequestDraftEntity.OWNER_PAGE.equals(ownerType)) {
            pageRepository.findById(ownerKey)
                    .filter(p -> projectId.equals(p.getProjectId()) && userId.equals(p.getUserId()))
                    .orElseThrow(() -> new ResourceNotFoundException("Sayfa bulunamadi: id=" + ownerKey));
        }
        String cleaned = sanitizer.sanitize(request.getPayload());

        RequestDraftEntity existing = requestDraftRepository
                .findByUserIdAndProjectIdAndOwnerTypeAndOwnerKey(userId, projectId, ownerType, ownerKey).orElse(null);
        long now = System.currentTimeMillis();
        if (existing == null) {
            if (request.getVersion() != null) {
                throw new DraftConflictException("Taslak baska bir oturumda silinmis; yeniden yukleyin");
            }
            if (requestDraftRepository.countByProjectIdAndUserId(projectId, userId) >= MAX_DRAFTS_PER_PROJECT) {
                throw new InvalidCollectionException("Bir projede en fazla " + MAX_DRAFTS_PER_PROJECT + " taslak saklanabilir");
            }
            RequestDraftEntity created = RequestDraftEntity.builder()
                    .id(UUID.randomUUID().toString())
                    .userId(userId)
                    .projectId(projectId)
                    .ownerType(ownerType)
                    .ownerKey(ownerKey)
                    .payload(cleaned)
                    .updatedAt(now)
                    .build();
            try {
                return toResponse(requestDraftRepository.saveAndFlush(created));
            } catch (org.springframework.dao.DataIntegrityViolationException e) {
                // Ayni anahtar baska bir istekle az once eklendi (benzersiz kisit yarisi): istemci surumu yenileyip tekrar dener.
                throw new DraftConflictException("Taslak ayni anda baska bir oturumda olusturuldu; yeniden yukleyin");
            }
        }
        if (!Objects.equals(existing.getVersion(), request.getVersion())) {
            throw new DraftConflictException("Taslak baska bir sekmede degisti; yeniden yukleyin");
        }
        existing.setPayload(cleaned);
        existing.setUpdatedAt(now);
        return toResponse(requestDraftRepository.saveAndFlush(existing));
    }

    @Transactional
    public void delete(String projectId, String userId, String ownerType, String ownerKey) {
        requireOwnedProject(projectId, userId);
        requestDraftRepository
                .findByUserIdAndProjectIdAndOwnerTypeAndOwnerKey(userId, projectId, normalizeOwnerType(ownerType), ownerKey == null ? "" : ownerKey.trim())
                .ifPresent(requestDraftRepository::delete);
    }

    private void requireOwnedProject(String projectId, String userId) {
        projectRepository.findById(projectId)
                .filter(p -> p.getUserId().equals(userId))
                .orElseThrow(() -> new ResourceNotFoundException("Proje bulunamadi: id=" + projectId));
    }

    private static String normalizeOwnerType(String ownerType) {
        String t = ownerType == null ? "" : ownerType.trim().toUpperCase(java.util.Locale.ROOT);
        if (!RequestDraftEntity.OWNER_CONSOLE_TAB.equals(t) && !RequestDraftEntity.OWNER_PAGE.equals(t)) {
            throw new InvalidCollectionException("ownerType CONSOLE_TAB ya da PAGE olmali");
        }
        return t;
    }

    private RequestDraftResponse toResponse(RequestDraftEntity e) {
        return RequestDraftResponse.builder()
                .id(e.getId())
                .projectId(e.getProjectId())
                .ownerType(e.getOwnerType())
                .ownerKey(e.getOwnerKey())
                .payload(e.getPayload())
                .version(e.getVersion())
                .updatedAt(e.getUpdatedAt())
                .build();
    }
}
