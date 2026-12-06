package com.rs.gridservice.exception;

/**
 * Koleksiyon ogesi (klasor/istek) ya da ortam degiskenleri istegi gecersiz: yanlis tur, klasor olmayan bir ustun
 * altina koyma, dongu (bir klasoru kendi alt klasorune tasima), derinlik/adet siniri, bozuk degisken listesi...
 * GlobalExceptionHandler bunu 400 Bad Request'e cevirir.
 */
public class InvalidCollectionException extends RuntimeException {

    public InvalidCollectionException(String message) {
        super(message);
    }
}
