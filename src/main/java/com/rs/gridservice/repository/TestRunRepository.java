package com.rs.gridservice.repository;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import com.rs.gridservice.entity.TestRunEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TestRunRepository extends JpaRepository<TestRunEntity, String> {

    Optional<TestRunEntity> findByProjectIdAndMode(String projectId, String mode);

    List<TestRunEntity> findByProjectIdIn(Collection<String> projectIds);

    void deleteByProjectIdAndMode(String projectId, String mode);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM TestRunEntity r WHERE r.projectId = :projectId")
    int deleteAllByProjectId(@Param("projectId") String projectId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM TestRunEntity r WHERE r.projectId NOT IN (SELECT p.id FROM ProjectEntity p)")
    int deleteOrphaned();

    @Query("SELECT COUNT(r) FROM TestRunEntity r WHERE r.projectId NOT IN (SELECT p.id FROM ProjectEntity p)")
    long countOrphaned();
}
