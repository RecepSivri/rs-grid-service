package com.rs.gridservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * Bir koleksiyon ogesini guncellerken (yeniden adlandirma, baska klasore tasima, istegi kaydetme) kullanilan
 * request body. parentId TAM-DEGER semantigindedir: null/bos = kok (bu yuzden bir ogeyi koke tasimak icin
 * parentId'yi bos gondermek yeter); istemci her zaman ogenin guncel halini gonderir. kind degismez.
 */
@Getter
@Setter
public class CollectionItemUpdateRequest {

    private String parentId;

    @NotBlank(message = "name bos olamaz")
    @Size(max = 200, message = "name en fazla 200 karakter olabilir")
    private String name;

    /** Yalnizca istekler icin; klasorlerde yok sayilir. */
    @Size(max = 200000, message = "payload cok buyuk")
    private String payload;

    /** Opsiyonel: verilmezse mevcut sira korunur (ust degistiyse yeni kardeslerin sonuna eklenir). */
    private Integer sortOrder;
}
