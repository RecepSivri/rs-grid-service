package com.rs.gridservice.repository;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import com.rs.gridservice.entity.TestRunItemEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface TestRunItemRepository extends JpaRepository<TestRunItemEntity, String> {

    /** Dashboard'un toplu okumasi (getRunsForUser) icin: PASS OLMAYANLARI, birden
     * fazla calistirma id'si uzerinden tek sorguda getirir -- gecen satirlar hic
     * okunmaz (bkz. TestRunResponse.problems, sadece sorun satirlari tasir). */
    List<TestRunItemEntity> findByTestRunIdInAndVerdictNotOrderBySortOrderAsc(Collection<String> testRunIds, String verdict);

    void deleteByTestRunId(String testRunId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM TestRunItemEntity i WHERE i.testRunId IN (SELECT r.id FROM TestRunEntity r WHERE r.projectId = :projectId)")
    int deleteAllByProjectId(@Param("projectId") String projectId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM TestRunItemEntity i WHERE i.testRunId NOT IN (SELECT r.id FROM TestRunEntity r)")
    int deleteOrphaned();

    @Query("SELECT COUNT(i) FROM TestRunItemEntity i WHERE i.testRunId NOT IN (SELECT r.id FROM TestRunEntity r)")
    long countOrphaned();
}
