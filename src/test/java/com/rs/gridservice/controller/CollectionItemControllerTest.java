package com.rs.gridservice.controller;

import com.rs.gridservice.dto.CollectionItemCreateRequest;
import com.rs.gridservice.dto.CollectionItemResponse;
import com.rs.gridservice.dto.CollectionItemUpdateRequest;
import com.rs.gridservice.service.CollectionItemService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CollectionItemControllerTest {

    @Mock
    private CollectionItemService collectionItemService;

    @InjectMocks
    private CollectionItemController controller;

    @Test
    void getItemsReturnsListFromService() {
        List<CollectionItemResponse> items = List.of(CollectionItemResponse.builder().id("i1").build());
        when(collectionItemService.getItems("project-1", "user-1")).thenReturn(items);

        ResponseEntity<List<CollectionItemResponse>> response = controller.getItems("project-1", "user-1");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isSameAs(items);
    }

    @Test
    void addItemReturnsCreatedWithLocation() {
        CollectionItemCreateRequest request = new CollectionItemCreateRequest();
        request.setKind("folder");
        request.setName("Auth");
        CollectionItemResponse created = CollectionItemResponse.builder().id("i1").kind("folder").name("Auth").build();
        when(collectionItemService.addItem("project-1", "user-1", request)).thenReturn(created);

        ResponseEntity<CollectionItemResponse> response = controller.addItem("project-1", "user-1", request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getHeaders().getLocation()).hasToString("/api/v1/projects/project-1/collection-items/i1");
        assertThat(response.getBody()).isSameAs(created);
    }

    @Test
    void editItemReturnsUpdatedItem() {
        CollectionItemUpdateRequest request = new CollectionItemUpdateRequest();
        request.setName("Yeni");
        CollectionItemResponse updated = CollectionItemResponse.builder().id("i1").name("Yeni").build();
        when(collectionItemService.editItem("project-1", "user-1", "i1", request)).thenReturn(updated);

        ResponseEntity<CollectionItemResponse> response = controller.editItem("project-1", "i1", "user-1", request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isSameAs(updated);
    }

    @Test
    void deleteItemReturnsNoContent() {
        ResponseEntity<Void> response = controller.deleteItem("project-1", "i1", "user-1");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        verify(collectionItemService).deleteItem("project-1", "user-1", "i1");
    }
}
