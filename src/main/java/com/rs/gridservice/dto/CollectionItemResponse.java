package com.rs.gridservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * CollectionItemEntity'nin disariya acilan hali.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CollectionItemResponse {

    private String id;
    private String projectId;
    private String parentId;
    private String kind;
    private String name;
    private int sortOrder;
    private String payload;
}
