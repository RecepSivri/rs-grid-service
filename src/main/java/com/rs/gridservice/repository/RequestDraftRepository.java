package com.rs.gridservice.repository;

import com.rs.gridservice.entity.RequestDraftEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface RequestDraftRepository extends JpaRepository<RequestDraftEntity, String> {

    List<RequestDraftEntity> findByProjectIdAndUserId(String projectId, String userId);

    Optional<RequestDraftEntity> findByUserIdAndProjectIdAndOwnerTypeAndOwnerKey(String userId, String projectId, String ownerType, String ownerKey);

    long countByProjectIdAndUserId(String projectId, String userId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM RequestDraftEntity d WHERE d.projectId = :projectId")
    int deleteAllByProjectId(@Param("projectId") String projectId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM RequestDraftEntity d WHERE d.userId = :userId")
    int deleteAllByUserId(@Param("userId") String userId);

    /** Bir sayfa silinince onun gomulu konsol taslaklari (tum kullanicilarin) silinir. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM RequestDraftEntity d WHERE d.ownerType = 'PAGE' AND d.ownerKey = :pageId")
    int deleteAllByPageId(@Param("pageId") String pageId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM RequestDraftEntity d WHERE d.userId = :userId AND d.projectId = :projectId AND d.ownerType = :ownerType AND d.ownerKey = :ownerKey")
    int deleteOne(@Param("userId") String userId, @Param("projectId") String projectId,
                  @Param("ownerType") String ownerType, @Param("ownerKey") String ownerKey);

    /** Yetim tarama: sahibi olan proje artik yok. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM RequestDraftEntity d WHERE d.projectId NOT IN (SELECT p.id FROM ProjectEntity p)")
    int deleteOrphanedByProject();

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM RequestDraftEntity d WHERE d.ownerType = 'PAGE' AND d.ownerKey NOT IN (SELECT g.id FROM PageEntity g)")
    int deleteOrphanedByPage();

    @Query("SELECT COUNT(d) FROM RequestDraftEntity d WHERE d.projectId NOT IN (SELECT p.id FROM ProjectEntity p)")
    long countOrphanedByProject();

    @Query("SELECT COUNT(d) FROM RequestDraftEntity d WHERE d.ownerType = 'PAGE' AND d.ownerKey NOT IN (SELECT g.id FROM PageEntity g)")
    long countOrphanedByPage();
}
