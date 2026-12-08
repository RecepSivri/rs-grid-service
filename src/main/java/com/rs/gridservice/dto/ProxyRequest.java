package com.rs.gridservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Map;

/**
 * Tarayici modunda hedef API'ye gidecek istek (bkz. proxy.OutboundProxyService).
 * {@code headers} HEDEF sunucuya gidecek basliklardir -- bu uygulamanin kendi oturum token'i
 * (Authorization: Bearer ...) proxy istegini yetkilendirir ve hedefe ILETILMEZ.
 * <p>
 * Govde ya {@code body} (UTF-8 metin) ya da {@code bodyBase64} (ham bayt -- multipart/form-data ve dosya yukleme
 * icin, Content-Type basligi sinirla birlikte {@code headers}'ta gelir) olarak verilir; ikisi birlikte verilemez.
 */
public record ProxyRequest(
        @NotBlank String method,
        @NotBlank @Size(max = 2048) String url,
        Map<String, String> headers,
        String body,
        String bodyBase64) {

    /** Yalniz metin govdeli istekler icin kisayol. */
    public ProxyRequest(String method, String url, Map<String, String> headers, String body) {
        this(method, url, headers, body, null);
    }
}
