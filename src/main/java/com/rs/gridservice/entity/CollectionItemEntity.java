package com.rs.gridservice.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * "collection_item" tablosuna karsilik gelen JPA entity'si. Bir projenin istek koleksiyonunu TEK bir agac
 * olarak tutar: her satir ya bir klasor (kind="folder") ya da kaydedilmis serbest bir istek (kind="request").
 * parentId null ise oge kokte durur; klasorler ic ice olabilir. payload yalnizca istekler icindir ve
 * method/path/header/govde/cikarma-kurallari gibi istegin tum tanimini tasiyan, ISTEMCININ sahip oldugu JSON
 * metnidir -- sunucu bicimini yorumlamaz (sema istemcide evrilebilsin diye), sadece boyutunu sinirlar.
 * Sahiplik PageField/RegressionSuiteItem ile AYNI desen: tek gercek sahip Project.userId.
 */
@Entity
@Table(name = "collection_item", indexes = @Index(name = "idx_collection_item_project", columnList = "project_id"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CollectionItemEntity {

    public static final String KIND_FOLDER = "folder";
    public static final String KIND_REQUEST = "request";

    @Id
    private String id;

    @Column(name = "project_id", nullable = false)
    private String projectId;

    @Column(name = "parent_id")
    private String parentId;

    @Column(nullable = false, length = 16)
    private String kind;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "payload", columnDefinition = "text")
    private String payload;
}
