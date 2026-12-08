package com.rs.gridservice.repository;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import com.rs.gridservice.entity.EnvEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EnvRepository extends JpaRepository<EnvEntity, String> {

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM EnvEntity e WHERE e.userId = :userId")
    int deleteAllByUserId(@Param("userId") String userId);
}
