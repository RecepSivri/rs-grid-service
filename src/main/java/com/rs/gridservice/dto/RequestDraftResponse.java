package com.rs.gridservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RequestDraftResponse {

    private String id;
    private String projectId;
    private String ownerType;
    private String ownerKey;
    private String payload;
    private Long version;
    private long updatedAt;
}
