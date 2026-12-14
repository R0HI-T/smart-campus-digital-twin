package com.smartcampus.smart_campus.dto;

import com.smartcampus.smart_campus.entity.EquipmentAllocationSource;
import com.smartcampus.smart_campus.entity.EquipmentAllocationStatus;
import com.smartcampus.smart_campus.entity.EquipmentCategory;
import com.smartcampus.smart_campus.entity.EquipmentStatus;
import java.time.Instant;

public record EquipmentAllocationResponse(
        Long allocationId,
        Long equipmentId,
        String assetTag,
        EquipmentCategory category,
        String equipmentName,
        EquipmentStatus equipmentStatus,
        Long labId,
        int roomNo,
        String labName,
        EquipmentAllocationStatus allocationStatus,
        Instant allocatedAt,
        Instant closedAt,
        EquipmentAllocationSource source) {
}
