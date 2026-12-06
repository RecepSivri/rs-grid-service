package com.rs.gridservice.service;

import com.rs.gridservice.dto.CollectionItemCreateRequest;
import com.rs.gridservice.dto.CollectionItemResponse;
import com.rs.gridservice.dto.CollectionItemUpdateRequest;

import java.util.List;

public interface CollectionItemService {

    /** Projenin tum agacini (klasorler + istekler) duz liste olarak, sortOrder'a gore dondurur. */
    List<CollectionItemResponse> getItems(String projectId, String userId);

    CollectionItemResponse addItem(String projectId, String userId, CollectionItemCreateRequest request);

    CollectionItemResponse editItem(String projectId, String userId, String itemId, CollectionItemUpdateRequest request);

    /** Ogeyi VE (klasorse) altindaki her seyi siler. */
    void deleteItem(String projectId, String userId, String itemId);
}
