package com.rs.gridservice.repository;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import com.rs.gridservice.entity.RegressionSuiteItemEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RegressionSuiteItemRepository extends JpaRepository<RegressionSuiteItemEntity, String> {

    List<RegressionSuiteItemEntity> findByProjectIdOrderBySortOrderAsc(String projectId);

    void deleteByProjectId(String projectId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM RegressionSuiteItemEntity r WHERE r.projectId = :projectId")
    int deleteAllByProjectId(@Param("projectId") String projectId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM RegressionSuiteItemEntity r WHERE r.pageId = :pageId")
    int deleteAllByPageId(@Param("pageId") String pageId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM RegressionSuiteItemEntity r WHERE r.projectId NOT IN (SELECT p.id FROM ProjectEntity p) OR r.pageId NOT IN (SELECT g.id FROM PageEntity g)")
    int deleteOrphaned();

    @Query("SELECT COUNT(r) FROM RegressionSuiteItemEntity r WHERE r.projectId NOT IN (SELECT p.id FROM ProjectEntity p) OR r.pageId NOT IN (SELECT g.id FROM PageEntity g)")
    long countOrphaned();
}
