package com.rs.gridservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Istek taslagi ekle/guncelle. Kullanici JWT'den alinir; govdede userId yoktur. version: istemcinin bildigi surum (yeni kayit icin null). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class RequestDraftUpsertRequest {

    @NotBlank
    private String ownerType;

    @NotBlank
    @Size(max = 200)
    private String ownerKey;

    @NotBlank
    private String payload;

    private Long version;
}
