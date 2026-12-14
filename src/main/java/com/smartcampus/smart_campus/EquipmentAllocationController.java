package com.smartcampus.smart_campus;

import com.smartcampus.smart_campus.dto.EquipmentAllocationRequest;
import com.smartcampus.smart_campus.dto.EquipmentAllocationResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class EquipmentAllocationController {

    private final EquipmentAllocationService allocationService;

    public EquipmentAllocationController(EquipmentAllocationService allocationService) {
        this.allocationService = allocationService;
    }

    @PostMapping("/api/equipment/{equipmentId}/allocations")
    public ResponseEntity<EquipmentAllocationResponse> assign(
            @PathVariable Long equipmentId,
            @Valid @RequestBody EquipmentAllocationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(allocationService.assign(equipmentId, request.labId()));
    }

    @PostMapping("/api/equipment/{equipmentId}/allocations/transfer")
    public ResponseEntity<EquipmentAllocationResponse> transfer(
            @PathVariable Long equipmentId,
            @Valid @RequestBody EquipmentAllocationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(allocationService.transfer(equipmentId, request.labId()));
    }

    @PostMapping("/api/equipment/{equipmentId}/allocations/return")
    public EquipmentAllocationResponse returnEquipment(@PathVariable Long equipmentId) {
        return allocationService.returnEquipment(equipmentId);
    }

    @GetMapping("/api/equipment/{equipmentId}/allocations/current")
    public EquipmentAllocationResponse getCurrent(@PathVariable Long equipmentId) {
        return allocationService.getCurrent(equipmentId);
    }

    @GetMapping("/api/equipment/{equipmentId}/allocations")
    public List<EquipmentAllocationResponse> getHistory(@PathVariable Long equipmentId) {
        return allocationService.getHistory(equipmentId);
    }

    @GetMapping("/api/labs/{labId}/equipment")
    public List<EquipmentAllocationResponse> getLabEquipment(@PathVariable Long labId) {
        return allocationService.getLabEquipment(labId);
    }
}
