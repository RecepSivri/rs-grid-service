package com.rs.gridservice.repository;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import com.rs.gridservice.entity.CollectionItemEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CollectionItemRepository extends JpaRepository<CollectionItemEntity, String> {

    List<CollectionItemEntity> findByProjectIdOrderBySortOrderAsc(String projectId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM CollectionItemEntity c WHERE c.projectId = :projectId")
    int deleteAllByProjectId(@Param("projectId") String projectId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM CollectionItemEntity c WHERE c.projectId NOT IN (SELECT p.id FROM ProjectEntity p)")
    int deleteOrphaned();

    @Query("SELECT COUNT(c) FROM CollectionItemEntity c WHERE c.projectId NOT IN (SELECT p.id FROM ProjectEntity p)")
    long countOrphaned();
}
