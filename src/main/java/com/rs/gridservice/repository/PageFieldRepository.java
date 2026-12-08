package com.rs.gridservice.repository;

import java.util.Collection;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import com.rs.gridservice.entity.PageFieldEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PageFieldRepository extends JpaRepository<PageFieldEntity, String> {

    List<PageFieldEntity> findByPageIdOrderBySortOrderAsc(String pageId);

    void deleteByPageId(String pageId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM PageFieldEntity f WHERE f.pageId IN :pageIds")
    int deleteAllByPageIdIn(@Param("pageIds") Collection<String> pageIds);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM PageFieldEntity f WHERE f.pageId NOT IN (SELECT p.id FROM PageEntity p)")
    int deleteOrphaned();

    @Query("SELECT COUNT(f) FROM PageFieldEntity f WHERE f.pageId NOT IN (SELECT p.id FROM PageEntity p)")
    long countOrphaned();
}
