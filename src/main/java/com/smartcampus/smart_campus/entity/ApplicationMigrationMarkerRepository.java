package com.smartcampus.smart_campus.entity;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface ApplicationMigrationMarkerRepository
        extends JpaRepository<ApplicationMigrationMarkerEntity, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select marker from ApplicationMigrationMarkerEntity marker "
            + "where marker.migrationKey = :migrationKey")
    Optional<ApplicationMigrationMarkerEntity> findByMigrationKeyForUpdate(
            @Param("migrationKey") String migrationKey);
}
