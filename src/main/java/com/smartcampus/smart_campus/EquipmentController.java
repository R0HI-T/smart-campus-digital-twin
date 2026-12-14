package com.smartcampus.smart_campus;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class EquipmentController {

    private final EquipmentAllocationService allocationService;

    public EquipmentController(EquipmentAllocationService allocationService) {
        this.allocationService = allocationService;
    }

    @DeleteMapping("/api/equipment/{equipmentId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteEquipment(@PathVariable Long equipmentId) {
        allocationService.deleteEquipment(equipmentId);
        return ResponseEntity.noContent().build();
    }
}
