package com.rs.gridservice.crypto;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Hassas sutunlar (project_auth token'lari, request_draft payload'i) icin AES-256-GCM sifreleme. Anahtar
 * RS_GRID_DATA_KEY ortam degiskeninden (base64, 32 bayt) gelir ve DataEncryptionConfig tarafindan acilista
 * verilir. Sifreli deger "enc:v1:" + base64(iv || sifreli metin || etiket) bicimindedir; onek yoksa deger eski
 * (duz metin) sayilir ve OKUNUR, bir sonraki yazmada sifrelenir. Anahtar log'a asla yazilmaz.
 */
public final class DataEncryption {

    static final String PREFIX = "enc:v1:";
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom RANDOM = new SecureRandom();

    private static volatile SecretKeySpec key;

    private DataEncryption() {
    }

    /** base64 32 bayt anahtari kurar; null/bos ise anahtari kaldirir (yalniz testler / anahtarsiz yerel calisma). */
    public static void configure(String base64Key) {
        if (base64Key == null || base64Key.isBlank()) {
            key = null;
            return;
        }
        byte[] raw;
        try {
            raw = Base64.getDecoder().decode(base64Key.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("RS_GRID_DATA_KEY gecerli bir base64 degil");
        }
        if (raw.length != 32) {
            throw new IllegalStateException("RS_GRID_DATA_KEY tam 32 bayt (base64) olmali: openssl rand -base64 32");
        }
        key = new SecretKeySpec(raw, "AES");
    }

    public static boolean isConfigured() {
        return key != null;
    }

    public static boolean isEncrypted(String value) {
        return value != null && value.startsWith(PREFIX);
    }

    /** Migrasyon icin: zaten sifreli (onekli) degeri oldugu gibi birakir (idempotent). Anahtar yoksa degeri aynen doner. */
    public static String encrypt(String plain) {
        if (isEncrypted(plain)) {
            return plain;
        }
        return encryptForStorage(plain);
    }

    /**
     * Kullanicinin yazdigi deger icin: onek kontrolu YAPILMAZ. Kullanici "enc:v1:..." ile baslayan bir token yazarsa
     * "zaten sifreli" sanilip duz metin kalmasin (ve sonra okunamayip 500 vermesin); her zaman sifrelenir.
     */
    public static String encryptForStorage(String plain) {
        if (plain == null || plain.isEmpty() || key == null) {
            return plain;
        }
        try {
            byte[] iv = new byte[IV_BYTES];
            RANDOM.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] cipherText = cipher.doFinal(plain.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            ByteBuffer buffer = ByteBuffer.allocate(iv.length + cipherText.length);
            buffer.put(iv).put(cipherText);
            return PREFIX + Base64.getEncoder().encodeToString(buffer.array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Sifreleme basarisiz", e);
        }
    }

    /** Onek yoksa (eski duz metin) degeri oldugu gibi doner. Sifreliyse ama anahtar yanlis/yoksa hata firlatir. */
    public static String decrypt(String stored) {
        if (!isEncrypted(stored)) {
            return stored;
        }
        if (key == null) {
            throw new IllegalStateException("Sifreli veri var ama RS_GRID_DATA_KEY tanimli degil");
        }
        try {
            byte[] all = Base64.getDecoder().decode(stored.substring(PREFIX.length()));
            if (all.length <= IV_BYTES) {
                throw new IllegalStateException("Sifreli veri bozuk");
            }
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, all, 0, IV_BYTES));
            byte[] plain = cipher.doFinal(all, IV_BYTES, all.length - IV_BYTES);
            return new String(plain, java.nio.charset.StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("Sifre cozulemedi (anahtar yanlis ya da veri bozuk)", e);
        }
    }
}
