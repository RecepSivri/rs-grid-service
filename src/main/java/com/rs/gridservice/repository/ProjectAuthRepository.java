package com.rs.gridservice.repository;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Modifying;
import com.rs.gridservice.entity.ProjectAuthEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProjectAuthRepository extends JpaRepository<ProjectAuthEntity, String> {

    /** Toplu silme: satiri YUKLEMEDEN siler, bu yuzden sifre cozme (anahtar yanlis/bozuk veri) silmeyi engellemez. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM ProjectAuthEntity a WHERE a.projectId = :projectId")
    int deleteAllByProjectId(@Param("projectId") String projectId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM ProjectAuthEntity a WHERE a.projectId NOT IN (SELECT p.id FROM ProjectEntity p)")
    int deleteOrphaned();

    @Query("SELECT COUNT(a) FROM ProjectAuthEntity a WHERE a.projectId NOT IN (SELECT p.id FROM ProjectEntity p)")
    long countOrphaned();
}
