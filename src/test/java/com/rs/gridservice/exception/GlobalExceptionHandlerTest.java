package com.rs.gridservice.exception;

import jakarta.validation.ConstraintViolationException;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.InternalServerErrorException;
import jakarta.ws.rs.NotAuthorizedException;
import jakarta.ws.rs.core.Response;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

import java.lang.reflect.Method;
import java.util.HashSet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void handlesResourceNotFound() {
        ResponseEntity<ApiError> response = handler.handleNotFound(new ResourceNotFoundException("bulunamadi"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody().status()).isEqualTo(404);
        assertThat(response.getBody().error()).isEqualTo("Not Found");
        assertThat(response.getBody().message()).isEqualTo("bulunamadi");
    }

    @Test
    void handlesUserAlreadyExists() {
        ResponseEntity<ApiError> response = handler.handleAlreadyExists(new UserAlreadyExistsException("zaten var"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody().message()).isEqualTo("zaten var");
    }

    @Test
    void handlesInvalidCredentials() {
        ResponseEntity<ApiError> response = handler.handleInvalidCredentials(new InvalidCredentialsException("gecersiz"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody().message()).isEqualTo("gecersiz");
    }

    @Test
    void handlesInvalidPagingConfigAsBadRequest() {
        ResponseEntity<ApiError> response = handler.handleInvalidPagingConfig(new InvalidPagingConfigException("Sayfalama ayari gecersiz: kind"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().status()).isEqualTo(400);
        assertThat(response.getBody().error()).isEqualTo("Bad Request");
        assertThat(response.getBody().message()).isEqualTo("Sayfalama ayari gecersiz: kind");
    }

    @Test
    void handlesInvalidCollectionAsBadRequest() {
        ResponseEntity<ApiError> response = handler.handleInvalidCollection(new InvalidCollectionException("Bir klasor kendi altina tasinamaz"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().message()).isEqualTo("Bir klasor kendi altina tasinamaz");
    }

    @Test
    void handlesInvalidPattern() {
        ResponseEntity<ApiError> response = handler.handleInvalidPattern(new InvalidPatternException("Gecersiz regex: ["));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().status()).isEqualTo(400);
        assertThat(response.getBody().error()).isEqualTo("Bad Request");
        assertThat(response.getBody().message()).isEqualTo("Gecersiz regex: [");
    }

    @Test
    void handlesKeycloakOperationError() {
        ResponseEntity<ApiError> response = handler.handleKeycloakError(
                new KeycloakOperationException("baglanti kurulamadi", new RuntimeException()));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
        assertThat(response.getBody().message()).contains("baglanti kurulamadi");
    }

    @Test
    void handlesValidationErrorsWithAndWithoutDefaultMessage() throws NoSuchMethodException {
        BindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "request");
        bindingResult.addError(new FieldError("request", "username", "username bos olamaz"));
        bindingResult.addError(new FieldError("request", "email", null, false, null, null, null));

        Method dummy = GlobalExceptionHandlerTest.class.getDeclaredMethod("dummyTarget", String.class);
        MethodArgumentNotValidException ex =
                new MethodArgumentNotValidException(new MethodParameter(dummy, 0), bindingResult);

        ResponseEntity<ApiError> response = handler.handleValidation(ex);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().fieldErrors())
                .containsEntry("username", "username bos olamaz")
                .containsEntry("email", "gecersiz deger");
    }

    @Test
    void handlesValidationErrorsWithDuplicateFieldKeepsFirstMessage() throws NoSuchMethodException {
        BindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "request");
        bindingResult.addError(new FieldError("request", "username", "ilk hata"));
        bindingResult.addError(new FieldError("request", "username", "ikinci hata"));

        Method dummy = GlobalExceptionHandlerTest.class.getDeclaredMethod("dummyTarget", String.class);
        MethodArgumentNotValidException ex =
                new MethodArgumentNotValidException(new MethodParameter(dummy, 0), bindingResult);

        ResponseEntity<ApiError> response = handler.handleValidation(ex);

        assertThat(response.getBody().fieldErrors()).containsEntry("username", "ilk hata");
    }

    @Test
    void handlesHandlerMethodValidationWithDetailMessage() {
        HandlerMethodValidationException ex = mock(HandlerMethodValidationException.class);
        ProblemDetail body = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        body.setDetail("liste elemani gecersiz");
        when(ex.getBody()).thenReturn(body);

        ResponseEntity<ApiError> response = handler.handleHandlerMethodValidation(ex);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().message()).isEqualTo("liste elemani gecersiz");
    }

    @Test
    void handlesHandlerMethodValidationWithoutDetailFallsBackToGenericMessage() {
        HandlerMethodValidationException ex = mock(HandlerMethodValidationException.class);
        when(ex.getBody()).thenReturn(ProblemDetail.forStatus(HttpStatus.BAD_REQUEST));

        ResponseEntity<ApiError> response = handler.handleHandlerMethodValidation(ex);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().message()).isEqualTo("Gecersiz istek");
    }

    @Test
    void handlesMissingRequestParameter() {
        ResponseEntity<ApiError> response = handler.handleMissingParameter(
                new MissingServletRequestParameterException("userId", "String"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().message()).contains("userId").contains("zorunlu");
    }

    @Test
    void handlesConstraintViolation() {
        ResponseEntity<ApiError> response = handler.handleConstraintViolation(
                new ConstraintViolationException("gecersiz parametre", new HashSet<>()));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().message()).isEqualTo("gecersiz parametre");
    }

    @Test
    void handlesNotReadableBody() {
        ResponseEntity<ApiError> response = handler.handleNotReadable(
                new HttpMessageNotReadableException("bad json", (org.springframework.http.HttpInputMessage) null));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().message()).contains("okunamadi");
    }

    @Test
    void handlesProxyExceptionWithItsOwnStatus() {
        ResponseEntity<ApiError> response = handler.handleProxy(new ProxyException(403, "engellendi"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody().status()).isEqualTo(403);
        assertThat(response.getBody().error()).isEqualTo("Forbidden");
        assertThat(response.getBody().message()).isEqualTo("engellendi");
    }

    @Test
    void mapsKeycloakAdminApi401ToBadGatewayWithScopeHint() {
        ResponseEntity<ApiError> response = handler.handleKeycloakHttpError(
                new NotAuthorizedException("HTTP 401 Unauthorized", Response.status(401).build()));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
        assertThat(response.getBody().status()).isEqualTo(502);
        assertThat(response.getBody().message()).contains("HTTP 401").contains("kc-admin-api");
    }

    @Test
    void mapsKeycloakAdminApi403ToBadGatewayWithScopeHint() {
        ResponseEntity<ApiError> response = handler.handleKeycloakHttpError(
                new ForbiddenException(Response.status(403).build()));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
        assertThat(response.getBody().message()).contains("HTTP 403").contains("view-users");
    }

    @Test
    void mapsOtherKeycloakAdminApiErrorsToBadGatewayWithoutScopeHint() {
        ResponseEntity<ApiError> response = handler.handleKeycloakHttpError(
                new InternalServerErrorException(Response.status(500).build()));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
        assertThat(response.getBody().message()).contains("HTTP 500").doesNotContain("kc-admin-api");
    }

    @Test
    void handlesGenericException() {
        ResponseEntity<ApiError> response = handler.handleGeneric(new HttpMediaTypeNotSupportedException("beklenmedik"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody().message()).contains("Beklenmeyen");
    }

    @SuppressWarnings("unused")
    private void dummyTarget(String value) {
    }
}
