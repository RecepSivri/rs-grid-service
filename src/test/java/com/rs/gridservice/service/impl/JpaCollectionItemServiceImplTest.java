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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JpaCollectionItemServiceImplTest {

    @Mock
    private CollectionItemRepository collectionItemRepository;
    @Mock
    private ProjectRepository projectRepository;

    private JpaCollectionItemServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new JpaCollectionItemServiceImpl(collectionItemRepository, projectRepository);
    }

    private void projectOwnedByUser() {
        when(projectRepository.findById("project-1")).thenReturn(Optional.of(
                ProjectEntity.builder().id("project-1").name("P").userId("user-1").technology("t").type("web").build()));
    }

    private CollectionItemEntity folder(String id, String parentId, int order) {
        return CollectionItemEntity.builder().id(id).projectId("project-1").parentId(parentId).kind("folder").name(id).sortOrder(order).build();
    }

    private CollectionItemEntity request(String id, String parentId, int order) {
        return CollectionItemEntity.builder().id(id).projectId("project-1").parentId(parentId).kind("request").name(id).sortOrder(order).payload("{}").build();
    }

    private void tree(CollectionItemEntity... items) {
        when(collectionItemRepository.findByProjectIdOrderBySortOrderAsc("project-1")).thenReturn(new ArrayList<>(List.of(items)));
    }

    private CollectionItemCreateRequest create(String parentId, String kind, String name, String payload) {
        CollectionItemCreateRequest r = new CollectionItemCreateRequest();
        r.setParentId(parentId);
        r.setKind(kind);
        r.setName(name);
        r.setPayload(payload);
        return r;
    }

    private CollectionItemUpdateRequest update(String parentId, String name, String payload, Integer sortOrder) {
        CollectionItemUpdateRequest r = new CollectionItemUpdateRequest();
        r.setParentId(parentId);
        r.setName(name);
        r.setPayload(payload);
        r.setSortOrder(sortOrder);
        return r;
    }

    @Test
    void getItemsReturnsMappedResponsesWhenOwned() {
        projectOwnedByUser();
        tree(folder("f1", null, 0), request("r1", "f1", 0));

        List<CollectionItemResponse> response = service.getItems("project-1", "user-1");

        assertThat(response).extracting(CollectionItemResponse::getId).containsExactly("f1", "r1");
        assertThat(response.get(1).getParentId()).isEqualTo("f1");
        assertThat(response.get(1).getPayload()).isEqualTo("{}");
    }

    @Test
    void getItemsThrowsNotFoundWhenProjectBelongsToSomeoneElse() {
        projectOwnedByUser();

        assertThatThrownBy(() -> service.getItems("project-1", "other-user")).isInstanceOf(ResourceNotFoundException.class);
        verify(collectionItemRepository, never()).findByProjectIdOrderBySortOrderAsc(any());
    }

    @Test
    void addItemAppendsToEndOfSiblingsAndKeepsRequestPayload() {
        projectOwnedByUser();
        tree(folder("f1", null, 0), request("r1", null, 4));

        CollectionItemResponse created = service.addItem("project-1", "user-1", create(null, "request", "  Login  ", "{\"method\":\"POST\"}"));

        assertThat(created.getId()).isNotBlank();
        assertThat(created.getName()).isEqualTo("Login");
        assertThat(created.getSortOrder()).isEqualTo(5);
        assertThat(created.getParentId()).isNull();
        assertThat(created.getPayload()).isEqualTo("{\"method\":\"POST\"}");
        ArgumentCaptor<CollectionItemEntity> saved = ArgumentCaptor.forClass(CollectionItemEntity.class);
        verify(collectionItemRepository).save(saved.capture());
        assertThat(saved.getValue().getProjectId()).isEqualTo("project-1");
    }

    @Test
    void addItemDropsPayloadForFolders() {
        projectOwnedByUser();
        tree();

        CollectionItemResponse created = service.addItem("project-1", "user-1", create("", "folder", "Auth", "ignored"));

        assertThat(created.getPayload()).isNull();
        assertThat(created.getParentId()).isNull();
        assertThat(created.getSortOrder()).isEqualTo(0);
    }

    @Test
    void addItemRejectsMissingParent() {
        projectOwnedByUser();
        tree();

        assertThatThrownBy(() -> service.addItem("project-1", "user-1", create("ghost", "request", "x", null)))
                .isInstanceOf(InvalidCollectionException.class).hasMessageContaining("bulunamadi");
        verify(collectionItemRepository, never()).save(any());
    }

    @Test
    void addItemRejectsRequestAsParent() {
        projectOwnedByUser();
        tree(request("r1", null, 0));

        assertThatThrownBy(() -> service.addItem("project-1", "user-1", create("r1", "request", "x", null)))
                .isInstanceOf(InvalidCollectionException.class).hasMessageContaining("klasor");
    }

    @Test
    void addItemRejectsWhenProjectIsFull() {
        projectOwnedByUser();
        List<CollectionItemEntity> many = new ArrayList<>();
        for (int i = 0; i < JpaCollectionItemServiceImpl.MAX_ITEMS; i++) {
            many.add(request("r" + i, null, i));
        }
        when(collectionItemRepository.findByProjectIdOrderBySortOrderAsc("project-1")).thenReturn(many);

        assertThatThrownBy(() -> service.addItem("project-1", "user-1", create(null, "request", "x", null)))
                .isInstanceOf(InvalidCollectionException.class);
    }

    @Test
    void addItemRejectsTooDeepNesting() {
        projectOwnedByUser();
        List<CollectionItemEntity> chain = new ArrayList<>();
        String parent = null;
        for (int i = 1; i <= JpaCollectionItemServiceImpl.MAX_DEPTH; i++) {
            chain.add(folder("f" + i, parent, 0));
            parent = "f" + i;
        }
        when(collectionItemRepository.findByProjectIdOrderBySortOrderAsc("project-1")).thenReturn(chain);

        assertThatThrownBy(() -> service.addItem("project-1", "user-1", create("f" + JpaCollectionItemServiceImpl.MAX_DEPTH, "folder", "x", null)))
                .isInstanceOf(InvalidCollectionException.class).hasMessageContaining("seviye");
    }

    @Test
    void editItemRenamesAndSavesPayloadForRequests() {
        projectOwnedByUser();
        tree(request("r1", null, 3));

        CollectionItemResponse edited = service.editItem("project-1", "user-1", "r1", update(null, "Yeni ad", "{\"a\":1}", null));

        assertThat(edited.getName()).isEqualTo("Yeni ad");
        assertThat(edited.getPayload()).isEqualTo("{\"a\":1}");
        assertThat(edited.getSortOrder()).isEqualTo(3);
        verify(collectionItemRepository).save(any(CollectionItemEntity.class));
    }

    @Test
    void editItemIgnoresPayloadForFolders() {
        projectOwnedByUser();
        tree(folder("f1", null, 0));

        CollectionItemResponse edited = service.editItem("project-1", "user-1", "f1", update(null, "Auth", "junk", null));

        assertThat(edited.getPayload()).isNull();
    }

    @Test
    void editItemMovesToNewFolderAndAppendsToItsEnd() {
        projectOwnedByUser();
        tree(folder("f1", null, 0), request("r1", null, 1), request("r2", "f1", 7));

        CollectionItemResponse edited = service.editItem("project-1", "user-1", "r1", update("f1", "r1", "{}", null));

        assertThat(edited.getParentId()).isEqualTo("f1");
        assertThat(edited.getSortOrder()).isEqualTo(8);
    }

    @Test
    void editItemMovesToRootWhenParentIdBlank() {
        projectOwnedByUser();
        tree(folder("f1", null, 0), request("r1", "f1", 0), request("r2", null, 2));

        CollectionItemResponse edited = service.editItem("project-1", "user-1", "r1", update("  ", "r1", "{}", null));

        assertThat(edited.getParentId()).isNull();
        assertThat(edited.getSortOrder()).isEqualTo(3);
    }

    @Test
    void editItemHonoursExplicitSortOrder() {
        projectOwnedByUser();
        tree(request("r1", null, 3));

        CollectionItemResponse edited = service.editItem("project-1", "user-1", "r1", update(null, "r1", "{}", 0));

        assertThat(edited.getSortOrder()).isEqualTo(0);
    }

    @Test
    void editItemRejectsMovingFolderIntoItself() {
        projectOwnedByUser();
        tree(folder("f1", null, 0));

        assertThatThrownBy(() -> service.editItem("project-1", "user-1", "f1", update("f1", "f1", null, null)))
                .isInstanceOf(InvalidCollectionException.class).hasMessageContaining("kendi altina");
        verify(collectionItemRepository, never()).save(any());
    }

    @Test
    void editItemRejectsMovingFolderIntoItsOwnDescendant() {
        projectOwnedByUser();
        tree(folder("f1", null, 0), folder("f2", "f1", 0), folder("f3", "f2", 0));

        assertThatThrownBy(() -> service.editItem("project-1", "user-1", "f1", update("f3", "f1", null, null)))
                .isInstanceOf(InvalidCollectionException.class).hasMessageContaining("kendi altina");
    }

    @Test
    void editItemRejectsMoveThatExceedsMaxDepthThroughSubtree() {
        projectOwnedByUser();
        List<CollectionItemEntity> chain = new ArrayList<>();
        String parent = null;
        for (int i = 1; i <= JpaCollectionItemServiceImpl.MAX_DEPTH - 1; i++) {
            chain.add(folder("deep" + i, parent, 0));
            parent = "deep" + i;
        }
        chain.add(folder("src", null, 1));
        chain.add(request("child", "src", 0));
        when(collectionItemRepository.findByProjectIdOrderBySortOrderAsc("project-1")).thenReturn(chain);

        // deep(MAX-1) + src + child = MAX + 1 seviye
        assertThatThrownBy(() -> service.editItem("project-1", "user-1", "src", update("deep" + (JpaCollectionItemServiceImpl.MAX_DEPTH - 1), "src", null, null)))
                .isInstanceOf(InvalidCollectionException.class).hasMessageContaining("seviye");
    }

    @Test
    void editItemThrowsNotFoundWhenItemMissing() {
        projectOwnedByUser();
        tree();

        assertThatThrownBy(() -> service.editItem("project-1", "user-1", "ghost", update(null, "x", null, null)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void deleteItemRemovesWholeSubtree() {
        projectOwnedByUser();
        tree(folder("f1", null, 0), folder("f2", "f1", 0), request("r1", "f2", 0), request("keep", null, 1));

        service.deleteItem("project-1", "user-1", "f1");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Iterable<CollectionItemEntity>> deleted = ArgumentCaptor.forClass(Iterable.class);
        verify(collectionItemRepository).deleteAll(deleted.capture());
        List<String> ids = new ArrayList<>();
        deleted.getValue().forEach(e -> ids.add(e.getId()));
        assertThat(ids).containsExactlyInAnyOrder("f1", "f2", "r1");
    }

    @Test
    void deleteItemThrowsNotFoundWhenItemMissing() {
        projectOwnedByUser();
        tree();

        assertThatThrownBy(() -> service.deleteItem("project-1", "user-1", "ghost")).isInstanceOf(ResourceNotFoundException.class);
        verify(collectionItemRepository, never()).deleteAll(any(Iterable.class));
    }
}
