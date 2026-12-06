package com.rs.gridservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * Koleksiyona yeni bir klasor ya da istek eklerken kullanilan request body. sortOrder istemciden alinmaz:
 * oge, ayni ustun altindaki kardeslerin sonuna eklenir.
 */
@Getter
@Setter
public class CollectionItemCreateRequest {

    /** null/bos = kokte. */
    private String parentId;

    @NotBlank(message = "kind bos olamaz")
    @Pattern(regexp = "folder|request", message = "kind 'folder' ya da 'request' olmali")
    private String kind;

    @NotBlank(message = "name bos olamaz")
    @Size(max = 200, message = "name en fazla 200 karakter olabilir")
    private String name;

    /** Yalnizca istekler icin: istegin tanimi (JSON metni). Klasorlerde yok sayilir. */
    @Size(max = 200000, message = "payload cok buyuk")
    private String payload;
}
