package com.rs.gridservice.exception;

import jakarta.validation.ConstraintViolationException;
import jakarta.ws.rs.WebApplicationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * rs-grid-service API'lerinden donen hatalari tutarli bir JSON formatina cevirir.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiError> handleNotFound(ResourceNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ApiError(HttpStatus.NOT_FOUND.value(), "Not Found", ex.getMessage()));
    }

    @ExceptionHandler(UserAlreadyExistsException.class)
    public ResponseEntity<ApiError> handleAlreadyExists(UserAlreadyExistsException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiError(HttpStatus.CONFLICT.value(), "Conflict", ex.getMessage()));
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<ApiError> handleInvalidCredentials(InvalidCredentialsException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(new ApiError(HttpStatus.UNAUTHORIZED.value(), "Unauthorized", ex.getMessage()));
    }

    /** Taslak surum uyusmazligi / iyimser kilit cakismasi: 409 (DataIntegrityViolation KASITLI olarak burada DEGIL: gercek hatalari gizlemesin). */
    @ExceptionHandler({DraftConflictException.class, org.springframework.orm.ObjectOptimisticLockingFailureException.class})
    public ResponseEntity<ApiError> handleDraftConflict(Exception ex) {
        log.warn("Es zamanli degisiklik cakismasi: {}", ex.getMessage());
        String msg = ex instanceof DraftConflictException ? ex.getMessage() : "Kayit eszamanli degistirildi; yeniden deneyin";
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiError(HttpStatus.CONFLICT.value(), "Conflict", msg));
    }

    @ExceptionHandler(InvalidPatternException.class)
    public ResponseEntity<ApiError> handleInvalidPattern(InvalidPatternException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ApiError(HttpStatus.BAD_REQUEST.value(), "Bad Request", ex.getMessage()));
    }

    @ExceptionHandler(InvalidPagingConfigException.class)
    public ResponseEntity<ApiError> handleInvalidPagingConfig(InvalidPagingConfigException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ApiError(HttpStatus.BAD_REQUEST.value(), "Bad Request", ex.getMessage()));
    }

    @ExceptionHandler(InvalidCollectionException.class)
    public ResponseEntity<ApiError> handleInvalidCollection(InvalidCollectionException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ApiError(HttpStatus.BAD_REQUEST.value(), "Bad Request", ex.getMessage()));
    }

    /** Giden istek proxy'sinin (bkz. proxy.OutboundProxyService) reddi/hatasi: durum kodu istisnanin kendisinde. */
    @ExceptionHandler(ProxyException.class)
    public ResponseEntity<ApiError> handleProxy(ProxyException ex) {
        HttpStatus status = HttpStatus.valueOf(ex.getStatus());
        return ResponseEntity.status(status)
                .body(new ApiError(status.value(), status.getReasonPhrase(), ex.getMessage()));
    }

    @ExceptionHandler(KeycloakOperationException.class)
    public ResponseEntity<ApiError> handleKeycloakError(KeycloakOperationException ex) {
        log.error("Keycloak Admin API hatasi", ex);
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                .body(new ApiError(HttpStatus.BAD_GATEWAY.value(), "Bad Gateway",
                        "Keycloak ile iletisimde bir hata olustu: " + ex.getMessage()));
    }

    /**
     * Keycloak Admin client'inin (RESTEasy) HTTP hata durumlarini firlattigi istisnalar
     * (NotAuthorizedException, ForbiddenException, ...). Uygulamada jakarta.ws.rs SADECE
     * Keycloak Admin API'ye giden cagrilarda kullaniliyor, bu yuzden buraya dusen her sey
     * "upstream" Keycloak hatasidir. Servis katmaninda ozel olarak yakalananlar (orn.
     * NotFoundException -> 404) buraya hic gelmez.
     *
     * Onceden bunlar genel Exception handler'ina dusup "Beklenmeyen bir hata olustu" (500)
     * donuyordu -- gercek sebep (servis hesabinin Admin API'ye 401 almasi) log'da gomulu
     * kaliyordu. Keycloak 26.8.2 tam olarak bu sekilde patladi: Admin API "kc-admin-api"
     * scope'u istemeye basladi, rs-grid-service client'inda yoktu.
     */
    @ExceptionHandler(WebApplicationException.class)
    public ResponseEntity<ApiError> handleKeycloakHttpError(WebApplicationException ex) {
        int upstreamStatus = ex.getResponse() != null ? ex.getResponse().getStatus() : -1;
        log.error("Keycloak Admin API HTTP {} dondu", upstreamStatus, ex);
        String message = (upstreamStatus == 401 || upstreamStatus == 403)
                ? "rs-grid-service'in Keycloak servis hesabi Admin API'ye erisemedi (HTTP " + upstreamStatus + "). "
                        + "Keycloak'ta bu client'a 'kc-admin-api' client scope'u (Default) ve realm-management "
                        + "rolleri (view-users, query-users, manage-users) atanmis olmali."
                : "Keycloak Admin API beklenmeyen bir yanit dondu (HTTP " + upstreamStatus + ")";
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                .body(new ApiError(HttpStatus.BAD_GATEWAY.value(), "Bad Gateway", message));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> fieldErrors = ex.getBindingResult().getFieldErrors().stream()
                .collect(Collectors.toMap(
                        FieldError::getField,
                        fe -> fe.getDefaultMessage() == null ? "gecersiz deger" : fe.getDefaultMessage(),
                        (a, b) -> a,
                        HashMap::new));
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ApiError(HttpStatus.BAD_REQUEST.value(), "Bad Request", "Gecersiz istek", fieldErrors));
    }

    /** @Valid @RequestBody List&lt;T&gt; (orn. PageFieldController.replaceFields) icin: her liste elemaninin
     * kendi @NotBlank/@NotNull ihlalleri MethodArgumentNotValidException DEGIL, bu ayri istisna turuyle
     * gelir (Spring 6.1+ "parametre dogrulama" mekanizmasi) -- ayri bir handler gerekiyor, yoksa genel
     * Exception.class handler'ina dusup 500 donuyor. */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ApiError> handleHandlerMethodValidation(HandlerMethodValidationException ex) {
        String detail = ex.getBody().getDetail();
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ApiError(HttpStatus.BAD_REQUEST.value(), "Bad Request", detail != null ? detail : "Gecersiz istek"));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiError> handleMissingParameter(MissingServletRequestParameterException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ApiError(HttpStatus.BAD_REQUEST.value(), "Bad Request",
                        "'" + ex.getParameterName() + "' parametresi zorunlu"));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiError> handleConstraintViolation(ConstraintViolationException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ApiError(HttpStatus.BAD_REQUEST.value(), "Bad Request", ex.getMessage()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleNotReadable(HttpMessageNotReadableException ex) {
        log.warn("Istek govdesi okunamadi", ex);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ApiError(HttpStatus.BAD_REQUEST.value(), "Bad Request",
                        "Istek govdesi okunamadi (gecersiz JSON veya alan degeri)"));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleGeneric(Exception ex) {
        log.error("Beklenmeyen hata", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new ApiError(HttpStatus.INTERNAL_SERVER_ERROR.value(), "Internal Server Error",
                        "Beklenmeyen bir hata olustu"));
    }
}
