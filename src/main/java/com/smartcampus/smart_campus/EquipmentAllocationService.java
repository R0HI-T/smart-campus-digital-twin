package com.smartcampus.smart_campus;

import com.smartcampus.smart_campus.dto.EquipmentAllocationResponse;
import com.smartcampus.smart_campus.entity.ComputerRepository;
import com.smartcampus.smart_campus.entity.EquipmentAllocationEntity;
import com.smartcampus.smart_campus.entity.EquipmentAllocationRepository;
import com.smartcampus.smart_campus.entity.EquipmentAllocationSource;
import com.smartcampus.smart_campus.entity.EquipmentAllocationStatus;
import com.smartcampus.smart_campus.entity.EquipmentEntity;
import com.smartcampus.smart_campus.entity.EquipmentRepository;
import com.smartcampus.smart_campus.entity.EquipmentStatus;
import com.smartcampus.smart_campus.entity.LabEntity;
import com.smartcampus.smart_campus.entity.RoomEntity;
import com.smartcampus.smart_campus.entity.RoomRepository;
import com.smartcampus.smart_campus.exception.EquipmentAllocationException;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EquipmentAllocationService {

    private final EquipmentRepository equipmentRepository;
    private final EquipmentAllocationRepository allocationRepository;
    private final RoomRepository roomRepository;
    private final ComputerRepository computerRepository;

    public EquipmentAllocationService(
            EquipmentRepository equipmentRepository,
            EquipmentAllocationRepository allocationRepository,
            RoomRepository roomRepository,
            ComputerRepository computerRepository) {
        this.equipmentRepository = equipmentRepository;
        this.allocationRepository = allocationRepository;
        this.roomRepository = roomRepository;
        this.computerRepository = computerRepository;
    }

    @Transactional
    public EquipmentAllocationResponse assign(Long equipmentId, Long labId) {
        EquipmentEntity equipment = lockEquipment(equipmentId);
        if (equipment.getStatus() != EquipmentStatus.OPERATIONAL) {
            throw new EquipmentAllocationException(
                    EquipmentAllocationException.Code.EQUIPMENT_NOT_OPERATIONAL,
                    "Only operational equipment can be assigned.");
        }
        LabEntity lab = resolveLab(labId);
        if (findActiveAllocation(equipmentId) != null) {
            throw activeAllocationConflict(equipmentId);
        }

        EquipmentAllocationEntity allocation = newAllocation(equipment, lab);
        allocationRepository.saveAndFlush(allocation);
        return toResponse(allocation);
    }

    @Transactional
    public EquipmentAllocationResponse transfer(Long equipmentId, Long destinationLabId) {
        EquipmentEntity equipment = lockEquipment(equipmentId);
        LabEntity destination = resolveLab(destinationLabId);
        EquipmentAllocationEntity current = requireActiveAllocation(equipmentId);
        if (current.getLab().getId().equals(destination.getId())) {
            throw new EquipmentAllocationException(
                    EquipmentAllocationException.Code.SAME_LAB,
                    "Equipment is already assigned to the destination lab.");
        }

        Instant now = Instant.now();
        current.setStatus(EquipmentAllocationStatus.TRANSFERRED);
        current.setClosedAt(now);
        allocationRepository.saveAndFlush(current);

        EquipmentAllocationEntity next = newAllocation(equipment, destination);
        next.setAllocatedAt(now);
        allocationRepository.saveAndFlush(next);
        return toResponse(next);
    }

    @Transactional
    public EquipmentAllocationResponse returnEquipment(Long equipmentId) {
        lockEquipment(equipmentId);
        EquipmentAllocationEntity current = requireActiveAllocation(equipmentId);
        current.setStatus(EquipmentAllocationStatus.RETURNED);
        current.setClosedAt(Instant.now());
        allocationRepository.saveAndFlush(current);

        return toResponse(current);
    }

    @Transactional(readOnly = true)
    public EquipmentAllocationResponse getCurrent(Long equipmentId) {
        requireEquipment(equipmentId);
        EquipmentAllocationEntity current = findActiveAllocation(equipmentId);
        if (current == null) {
            throw new EquipmentAllocationException(
                    EquipmentAllocationException.Code.CURRENT_ALLOCATION_NOT_FOUND,
                    "Equipment " + equipmentId + " has no active allocation.");
        }
        return toResponse(current);
    }

    @Transactional(readOnly = true)
    public List<EquipmentAllocationResponse> getHistory(Long equipmentId) {
        requireEquipment(equipmentId);
        return allocationRepository.findAllByEquipment_IdOrderByAllocatedAtDescIdDesc(equipmentId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<EquipmentAllocationResponse> getLabEquipment(Long labId) {
        resolveLab(labId);
        return allocationRepository.findAllByLab_IdAndStatusOrderByAllocatedAtDescIdDesc(
                        labId, EquipmentAllocationStatus.ACTIVE)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public void deleteEquipment(Long equipmentId) {
        EquipmentEntity equipment = lockEquipment(equipmentId);
        if (allocationRepository.existsByEquipment_Id(equipmentId)) {
            throw new EquipmentAllocationException(
                    EquipmentAllocationException.Code.ALLOCATION_HISTORY_EXISTS,
                    "Equipment with allocation history cannot be deleted.");
        }
        if (computerRepository.existsByEquipment_Id(equipmentId)) {
            throw new EquipmentAllocationException(
                    EquipmentAllocationException.Code.EQUIPMENT_LINKED_TO_COMPUTER,
                    "Equipment linked to a computer record cannot be deleted.");
        }
        equipmentRepository.delete(equipment);
        equipmentRepository.flush();
    }

    private EquipmentEntity lockEquipment(Long equipmentId) {
        return equipmentRepository.findByIdForUpdate(equipmentId)
                .orElseThrow(() -> new EquipmentAllocationException(
                        EquipmentAllocationException.Code.EQUIPMENT_NOT_FOUND,
                        "Equipment " + equipmentId + " was not found."));
    }

    private void requireEquipment(Long equipmentId) {
        if (!equipmentRepository.existsById(equipmentId)) {
            throw new EquipmentAllocationException(
                    EquipmentAllocationException.Code.EQUIPMENT_NOT_FOUND,
                    "Equipment " + equipmentId + " was not found.");
        }
    }

    private LabEntity resolveLab(Long labId) {
        RoomEntity room = roomRepository.findById(labId)
                .orElseThrow(() -> new EquipmentAllocationException(
                        EquipmentAllocationException.Code.LAB_NOT_FOUND,
                        "Lab " + labId + " was not found."));
        if (!(room instanceof LabEntity lab)) {
            throw new EquipmentAllocationException(
                    EquipmentAllocationException.Code.INVALID_LAB,
                    "Room " + labId + " is not a laboratory.");
        }
        return lab;
    }

    private EquipmentAllocationEntity findActiveAllocation(Long equipmentId) {
        return allocationRepository.findByEquipment_IdAndStatus(
                        equipmentId, EquipmentAllocationStatus.ACTIVE)
                .orElse(null);
    }

    private EquipmentAllocationEntity requireActiveAllocation(Long equipmentId) {
        EquipmentAllocationEntity current = findActiveAllocation(equipmentId);
        if (current == null) {
            throw new EquipmentAllocationException(
                    EquipmentAllocationException.Code.NO_ACTIVE_ALLOCATION,
                    "Equipment " + equipmentId + " has no active allocation.");
        }
        return current;
    }

    private EquipmentAllocationException activeAllocationConflict(Long equipmentId) {
        return new EquipmentAllocationException(
                EquipmentAllocationException.Code.ALLOCATION_CONFLICT,
                "Equipment " + equipmentId + " already has an active allocation.");
    }

    private EquipmentAllocationEntity newAllocation(
            EquipmentEntity equipment,
            LabEntity lab) {
        EquipmentAllocationEntity allocation = new EquipmentAllocationEntity();
        allocation.setEquipment(equipment);
        allocation.setLab(lab);
        allocation.setStatus(EquipmentAllocationStatus.ACTIVE);
        allocation.setAllocatedAt(Instant.now());
        allocation.setSource(EquipmentAllocationSource.API);
        return allocation;
    }

    private EquipmentAllocationResponse toResponse(EquipmentAllocationEntity allocation) {
        EquipmentEntity equipment = allocation.getEquipment();
        LabEntity lab = allocation.getLab();
        return new EquipmentAllocationResponse(
                allocation.getId(),
                equipment.getId(),
                equipment.getAssetTag(),
                equipment.getCategory(),
                equipment.getEquipmentName(),
                equipment.getStatus(),
                lab.getId(),
                lab.getRoomNo(),
                lab.getLabName(),
                allocation.getStatus(),
                allocation.getAllocatedAt(),
                allocation.getClosedAt(),
                allocation.getSource());
    }
}
