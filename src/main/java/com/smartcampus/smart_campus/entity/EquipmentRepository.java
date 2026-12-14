package com.smartcampus.smart_campus.entity;

import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EquipmentRepository extends JpaRepository<EquipmentEntity, Long> {

    boolean existsByAssetTag(String assetTag);

    Optional<EquipmentEntity> findByAssetTag(String assetTag);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select equipment from EquipmentEntity equipment where equipment.id = :equipmentId")
    Optional<EquipmentEntity> findByIdForUpdate(@Param("equipmentId") Long equipmentId);
}
