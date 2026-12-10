package com.rs.gridservice.exception;

import jakarta.ws.rs.WebApplicationException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** GlobalExceptionHandlerTest'in kapsamadigi dallar: taslak cakismasi (409) ve cevapsiz Keycloak hatasi. */
class GlobalExceptionHandlerGapsTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void draftConflictKeepsItsOwnMessage() {
        ResponseEntity<ApiError> response = handler.handleDraftConflict(new DraftConflictException("baska sekmede degisti"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody().message()).isEqualTo("baska sekmede degisti");
    }

    @Test
    void optimisticLockFailureGetsGenericConflictMessage() {
        ResponseEntity<ApiError> response =
                handler.handleDraftConflict(new ObjectOptimisticLockingFailureException(Object.class, "id"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody().message()).contains("eszamanli");
    }

    @Test
    void keycloakHttpErrorWithoutResponseIsStillBadGateway() {
        WebApplicationException ex = mock(WebApplicationException.class);
        when(ex.getResponse()).thenReturn(null);

        ResponseEntity<ApiError> response = handler.handleKeycloakHttpError(ex);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
    }
}
