package com.rs.gridservice.repository;

import com.rs.gridservice.entity.CollectionItemEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CollectionItemRepository extends JpaRepository<CollectionItemEntity, String> {

    List<CollectionItemEntity> findByProjectIdOrderBySortOrderAsc(String projectId);
}
