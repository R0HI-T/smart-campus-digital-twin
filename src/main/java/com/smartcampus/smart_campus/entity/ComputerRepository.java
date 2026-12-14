package com.smartcampus.smart_campus.entity;

import java.util.List;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ComputerRepository extends JpaRepository<ComputerEntity, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select computer from ComputerEntity computer order by computer.id")
    List<ComputerEntity> findAllForEquipmentMigration();

    boolean existsByEquipment_Id(Long equipmentId);

    @Query("""
            select count(computer)
            from ComputerEntity computer
            where computer.equipment is not null
              and exists (
                  select allocation.id
                  from EquipmentAllocationEntity allocation
                  where allocation.equipment = computer.equipment
                    and allocation.equipment.category = com.smartcampus.smart_campus.entity.EquipmentCategory.COMPUTER
                    and allocation.lab.id = :labId
                    and allocation.status = :status
              )
            """)
    long countCurrentlyAllocatedToLab(
            @Param("labId") Long labId,
            @Param("status") EquipmentAllocationStatus status);

    @Query("""
            select computer
            from ComputerEntity computer
            where computer.equipment is not null
              and exists (
                  select allocation.id
                  from EquipmentAllocationEntity allocation
                  where allocation.equipment = computer.equipment
                    and allocation.equipment.category = com.smartcampus.smart_campus.entity.EquipmentCategory.COMPUTER
                    and allocation.lab.id = :labId
                    and allocation.status = :status
              )
            order by computer.id
            """)
    List<ComputerEntity> findAllCurrentlyAllocatedToLab(
            @Param("labId") Long labId,
            @Param("status") EquipmentAllocationStatus status);
}
