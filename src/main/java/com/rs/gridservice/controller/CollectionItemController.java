package com.rs.gridservice.controller;

import com.rs.gridservice.dto.CollectionItemCreateRequest;
import com.rs.gridservice.dto.CollectionItemResponse;
import com.rs.gridservice.dto.CollectionItemUpdateRequest;
import com.rs.gridservice.service.CollectionItemService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

/**
 * Bir projenin istek koleksiyonu (klasorler + kaydedilmis serbest istekler). Sabit 6 CRUD slotuna bagli olan
 * Page'den bagimsizdir. "/api/v1/projects/**" altinda oldugu icin SecurityConfig'teki genel proje kuralina
 * (project-management) tabidir -- ayri bir kural gerekmez.
 */
@RestController
@RequestMapping("/api/v1/projects/{projectId}/collection-items")
@RequiredArgsConstructor
public class CollectionItemController {

    private final CollectionItemService collectionItemService;

    @GetMapping
    public ResponseEntity<List<CollectionItemResponse>> getItems(
            @PathVariable String projectId,
            @RequestParam String userId) {
        return ResponseEntity.ok(collectionItemService.getItems(projectId, userId));
    }

    @PostMapping
    public ResponseEntity<CollectionItemResponse> addItem(
            @PathVariable String projectId,
            @RequestParam String userId,
            @Valid @RequestBody CollectionItemCreateRequest request) {
        CollectionItemResponse created = collectionItemService.addItem(projectId, userId, request);
        return ResponseEntity
                .created(URI.create("/api/v1/projects/" + projectId + "/collection-items/" + created.getId()))
                .body(created);
    }

    @PutMapping("/{itemId}")
    public ResponseEntity<CollectionItemResponse> editItem(
            @PathVariable String projectId,
            @PathVariable String itemId,
            @RequestParam String userId,
            @Valid @RequestBody CollectionItemUpdateRequest request) {
        return ResponseEntity.ok(collectionItemService.editItem(projectId, userId, itemId, request));
    }

    @DeleteMapping("/{itemId}")
    public ResponseEntity<Void> deleteItem(
            @PathVariable String projectId,
            @PathVariable String itemId,
            @RequestParam String userId) {
        collectionItemService.deleteItem(projectId, userId, itemId);
        return ResponseEntity.noContent().build();
    }
}
