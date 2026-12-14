package com.smartcampus.smart_campus.entity;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EquipmentAllocationRepository
        extends JpaRepository<EquipmentAllocationEntity, Long> {

    Optional<EquipmentAllocationEntity> findByEquipment_IdAndStatus(
            Long equipmentId,
            EquipmentAllocationStatus status);

    boolean existsByEquipment_IdAndStatus(
            Long equipmentId,
            EquipmentAllocationStatus status);

    boolean existsByEquipment_Id(Long equipmentId);

    boolean existsByLab_Id(Long labId);

    List<EquipmentAllocationEntity> findAllByEquipment_IdOrderByAllocatedAtDescIdDesc(
            Long equipmentId);

    List<EquipmentAllocationEntity> findAllByLab_IdAndStatusOrderByAllocatedAtDescIdDesc(
            Long labId,
            EquipmentAllocationStatus status);

    List<EquipmentAllocationEntity> findAllByLab_IdAndSource(Long labId, EquipmentAllocationSource source);
}
