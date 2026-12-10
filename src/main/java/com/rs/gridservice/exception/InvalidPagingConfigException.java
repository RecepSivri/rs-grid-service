package com.rs.gridservice.exception;

/**
 * Sayfanin sayfalama sozlesmesi (pages.paging_config) gecersiz: bozuk JSON, bilinmeyen tur, gecersiz parametre
 * adi/yer, yasakli header, gecersiz JSON Pointer, sinir asimi... GlobalExceptionHandler bunu 400 Bad Request'e cevirir.
 */
public class InvalidPagingConfigException extends RuntimeException {

    public InvalidPagingConfigException(String message) {
        super(message);
    }
}
