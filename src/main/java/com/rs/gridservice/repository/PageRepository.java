package com.rs.gridservice.repository;

import java.util.List;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import com.rs.gridservice.entity.PageEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PageRepository extends JpaRepository<PageEntity, String> {

    @Query("SELECT p.id FROM PageEntity p WHERE p.projectId = :projectId")
    List<String> findIdsByProjectId(@Param("projectId") String projectId);

    @Query("SELECT p.id FROM PageEntity p WHERE p.userId = :userId")
    List<String> findIdsByUserId(@Param("userId") String userId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM PageEntity p WHERE p.projectId = :projectId")
    int deleteAllByProjectId(@Param("projectId") String projectId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM PageEntity p WHERE p.userId = :userId")
    int deleteAllByUserId(@Param("userId") String userId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM PageEntity p WHERE p.projectId NOT IN (SELECT j.id FROM ProjectEntity j)")
    int deleteOrphaned();

    @Query("SELECT COUNT(p) FROM PageEntity p WHERE p.projectId NOT IN (SELECT j.id FROM ProjectEntity j)")
    long countOrphaned();
}
