package com.rs.gridservice.controller;

import com.rs.gridservice.dto.RequestDraftResponse;
import com.rs.gridservice.dto.RequestDraftUpsertRequest;
import com.rs.gridservice.service.RequestDraftService;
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
class RequestDraftControllerTest {

    @Mock
    private RequestDraftService requestDraftService;
    @InjectMocks
    private RequestDraftController controller;

    @Test
    void listReturnsDraftsOfTheUser() {
        List<RequestDraftResponse> drafts = List.of(RequestDraftResponse.builder().id("d1").build());
        when(requestDraftService.list("p1", "u1")).thenReturn(drafts);

        ResponseEntity<List<RequestDraftResponse>> response = controller.list("p1", "u1");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isSameAs(drafts);
    }

    @Test
    void upsertReturnsSavedDraft() {
        RequestDraftUpsertRequest request = new RequestDraftUpsertRequest("request", "k", "{}", null);
        RequestDraftResponse saved = RequestDraftResponse.builder().id("d1").build();
        when(requestDraftService.upsert("p1", "u1", request)).thenReturn(saved);

        ResponseEntity<RequestDraftResponse> response = controller.upsert("p1", "u1", request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isSameAs(saved);
    }

    @Test
    void deleteReturnsNoContent() {
        ResponseEntity<Void> response = controller.delete("p1", "u1", "request", "k");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        verify(requestDraftService).delete("p1", "u1", "request", "k");
    }
}
