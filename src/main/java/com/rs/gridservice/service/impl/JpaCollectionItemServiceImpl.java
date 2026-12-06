package com.rs.gridservice.service.impl;

import com.rs.gridservice.dto.CollectionItemCreateRequest;
import com.rs.gridservice.dto.CollectionItemResponse;
import com.rs.gridservice.dto.CollectionItemUpdateRequest;
import com.rs.gridservice.entity.CollectionItemEntity;
import com.rs.gridservice.entity.ProjectEntity;
import com.rs.gridservice.exception.InvalidCollectionException;
import com.rs.gridservice.exception.ResourceNotFoundException;
import com.rs.gridservice.repository.CollectionItemRepository;
import com.rs.gridservice.repository.ProjectRepository;
import com.rs.gridservice.service.CollectionItemService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Bir projenin istek koleksiyonunu ("collection_item" tablosu) yoneten servis. Agac kurallari BURADA
 * zorlanir (istemciye guvenilmez): ust oge var olmali ve klasor olmali, bir klasor kendi altina
 * tasinamaz (dongu), derinlik ve adet sinirlidir, silme alt agaci da kapsar. Sahiplik
 * JpaRegressionSuiteItemServiceImpl ile AYNI desen: proje bulunamadi/baska kullaniciya aitse "bulunamadi".
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class JpaCollectionItemServiceImpl implements CollectionItemService {

    /** Bir projedeki en fazla oge (klasor + istek) -- kotuye kullanimi ve devasa agaclari sinirlar. */
    static final int MAX_ITEMS = 1000;
    /** Klasor ic ice derinligi (kokteki oge 1. seviye) -- arayuzun okunabilirligi ve ozyineleme guvenligi icin. */
    static final int MAX_DEPTH = 8;

    private final CollectionItemRepository collectionItemRepository;
    private final ProjectRepository projectRepository;

    @Override
    public List<CollectionItemResponse> getItems(String projectId, String userId) {
        findOwnedProject(projectId, userId);
        return collectionItemRepository.findByProjectIdOrderBySortOrderAsc(projectId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public CollectionItemResponse addItem(String projectId, String userId, CollectionItemCreateRequest request) {
        findOwnedProject(projectId, userId);
        List<CollectionItemEntity> all = collectionItemRepository.findByProjectIdOrderBySortOrderAsc(projectId);
        if (all.size() >= MAX_ITEMS) {
            throw new InvalidCollectionException("Bir projede en fazla " + MAX_ITEMS + " koleksiyon ogesi olabilir");
        }
        Map<String, CollectionItemEntity> byId = index(all);

        String parentId = normalizeParentId(request.getParentId());
        validateParent(byId, parentId, null);
        if (depthOf(byId, parentId) + 1 > MAX_DEPTH) {
            throw new InvalidCollectionException("Klasorler en fazla " + MAX_DEPTH + " seviye ic ice olabilir");
        }

        boolean isRequest = CollectionItemEntity.KIND_REQUEST.equals(request.getKind());
        CollectionItemEntity entity = CollectionItemEntity.builder()
                .id(UUID.randomUUID().toString())
                .projectId(projectId)
                .parentId(parentId)
                .kind(request.getKind())
                .name(request.getName().trim())
                .sortOrder(nextSortOrder(all, parentId, null))
                .payload(isRequest ? request.getPayload() : null)
                .build();
        collectionItemRepository.save(entity);
        log.info("Koleksiyon ogesi olusturuldu: id={}, projectId={}, kind={}", entity.getId(), projectId, entity.getKind());
        return toResponse(entity);
    }

    @Override
    @Transactional
    public CollectionItemResponse editItem(String projectId, String userId, String itemId, CollectionItemUpdateRequest request) {
        findOwnedProject(projectId, userId);
        List<CollectionItemEntity> all = collectionItemRepository.findByProjectIdOrderBySortOrderAsc(projectId);
        Map<String, CollectionItemEntity> byId = index(all);
        CollectionItemEntity item = byId.get(itemId);
        if (item == null) {
            throw new ResourceNotFoundException("Koleksiyon ogesi bulunamadi: id=" + itemId);
        }

        String newParentId = normalizeParentId(request.getParentId());
        boolean parentChanged = !Objects.equals(newParentId, item.getParentId());
        if (parentChanged) {
            validateParent(byId, newParentId, item.getId());
            int deepest = depthOf(byId, newParentId) + subtreeHeight(all, item.getId());
            if (deepest > MAX_DEPTH) {
                throw new InvalidCollectionException("Klasorler en fazla " + MAX_DEPTH + " seviye ic ice olabilir");
            }
            item.setParentId(newParentId);
        }

        item.setName(request.getName().trim());
        if (CollectionItemEntity.KIND_REQUEST.equals(item.getKind())) {
            item.setPayload(request.getPayload());
        }
        if (request.getSortOrder() != null) {
            item.setSortOrder(request.getSortOrder());
        } else if (parentChanged) {
            item.setSortOrder(nextSortOrder(all, newParentId, item.getId()));
        }

        collectionItemRepository.save(item);
        log.info("Koleksiyon ogesi guncellendi: id={}, projectId={}", itemId, projectId);
        return toResponse(item);
    }

    @Override
    @Transactional
    public void deleteItem(String projectId, String userId, String itemId) {
        findOwnedProject(projectId, userId);
        List<CollectionItemEntity> all = collectionItemRepository.findByProjectIdOrderBySortOrderAsc(projectId);
        Map<String, CollectionItemEntity> byId = index(all);
        if (!byId.containsKey(itemId)) {
            throw new ResourceNotFoundException("Koleksiyon ogesi bulunamadi: id=" + itemId);
        }

        Map<String, List<CollectionItemEntity>> children = childrenByParent(all);
        List<CollectionItemEntity> doomed = new ArrayList<>();
        collectSubtree(byId.get(itemId), children, doomed);
        collectionItemRepository.deleteAll(doomed);
        log.info("Koleksiyon ogesi silindi: id={}, projectId={}, silinenOgeSayisi={}", itemId, projectId, doomed.size());
    }

    // ---- agac yardimcilari ----

    private static String normalizeParentId(String parentId) {
        return parentId == null || parentId.isBlank() ? null : parentId;
    }

    private static Map<String, CollectionItemEntity> index(List<CollectionItemEntity> all) {
        Map<String, CollectionItemEntity> byId = new HashMap<>();
        for (CollectionItemEntity e : all) {
            byId.put(e.getId(), e);
        }
        return byId;
    }

    private static Map<String, List<CollectionItemEntity>> childrenByParent(List<CollectionItemEntity> all) {
        Map<String, List<CollectionItemEntity>> children = new HashMap<>();
        for (CollectionItemEntity e : all) {
            if (e.getParentId() != null) {
                children.computeIfAbsent(e.getParentId(), k -> new ArrayList<>()).add(e);
            }
        }
        return children;
    }

    /** Ust (parentId) kokten baska bir seyse var olmali ve klasor olmali; movingId verildiyse (tasima) ust,
     * tasinan ogenin kendisi ya da herhangi bir alt ogesi OLAMAZ (dongu). */
    private static void validateParent(Map<String, CollectionItemEntity> byId, String parentId, String movingId) {
        if (parentId == null) {
            return;
        }
        CollectionItemEntity parent = byId.get(parentId);
        if (parent == null) {
            throw new InvalidCollectionException("Ust klasor bulunamadi");
        }
        if (!CollectionItemEntity.KIND_FOLDER.equals(parent.getKind())) {
            throw new InvalidCollectionException("Ust oge bir klasor olmali");
        }
        if (movingId == null) {
            return;
        }
        CollectionItemEntity cursor = parent;
        int guard = 0;
        while (cursor != null && guard++ <= byId.size()) {
            if (cursor.getId().equals(movingId)) {
                throw new InvalidCollectionException("Bir klasor kendi altina tasinamaz");
            }
            cursor = cursor.getParentId() == null ? null : byId.get(cursor.getParentId());
        }
    }

    /** id'li ogenin derinligi (kok = 0, kokteki oge = 1 ...). Bozuk (dongulu) veriye karsi sonlu. */
    private static int depthOf(Map<String, CollectionItemEntity> byId, String id) {
        int depth = 0;
        String cursor = id;
        while (cursor != null && depth <= byId.size()) {
            CollectionItemEntity e = byId.get(cursor);
            if (e == null) {
                break;
            }
            depth++;
            cursor = e.getParentId();
        }
        return depth;
    }

    /** Ogenin kendisi DAHIL alt agacin yuksekligi (yaprak = 1). */
    private static int subtreeHeight(List<CollectionItemEntity> all, String id) {
        return height(id, childrenByParent(all), 0, all.size());
    }

    private static int height(String id, Map<String, List<CollectionItemEntity>> children, int level, int limit) {
        if (level > limit) {
            return 1;
        }
        int best = 0;
        for (CollectionItemEntity child : children.getOrDefault(id, List.of())) {
            best = Math.max(best, height(child.getId(), children, level + 1, limit));
        }
        return best + 1;
    }

    private static void collectSubtree(CollectionItemEntity item, Map<String, List<CollectionItemEntity>> children, List<CollectionItemEntity> out) {
        out.add(item);
        for (CollectionItemEntity child : children.getOrDefault(item.getId(), List.of())) {
            collectSubtree(child, children, out);
        }
    }

    /** parentId'nin kardesleri arasindaki en buyuk sortOrder + 1 (excludeId = tasinan oge, kendi sirasi sayilmaz). */
    private static int nextSortOrder(List<CollectionItemEntity> all, String parentId, String excludeId) {
        int max = -1;
        for (CollectionItemEntity e : all) {
            if (Objects.equals(e.getParentId(), parentId) && !e.getId().equals(excludeId)) {
                max = Math.max(max, e.getSortOrder());
            }
        }
        return max + 1;
    }

    /** Kaydi bulur ve gercekten userId'ye ait oldugunu dogrular; degilse "bulunamadi" ile aynen davranir. */
    private ProjectEntity findOwnedProject(String projectId, String userId) {
        return projectRepository.findById(projectId)
                .filter(entity -> entity.getUserId().equals(userId))
                .orElseThrow(() -> new ResourceNotFoundException("Proje bulunamadi: id=" + projectId));
    }

    private CollectionItemResponse toResponse(CollectionItemEntity entity) {
        return CollectionItemResponse.builder()
                .id(entity.getId())
                .projectId(entity.getProjectId())
                .parentId(entity.getParentId())
                .kind(entity.getKind())
                .name(entity.getName())
                .sortOrder(entity.getSortOrder())
                .payload(entity.getPayload())
                .build();
    }
}
