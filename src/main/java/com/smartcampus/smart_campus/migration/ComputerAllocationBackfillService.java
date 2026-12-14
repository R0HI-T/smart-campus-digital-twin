package com.smartcampus.smart_campus.migration;

import com.smartcampus.smart_campus.entity.ApplicationMigrationMarkerEntity;
import com.smartcampus.smart_campus.entity.ApplicationMigrationMarkerRepository;
import com.smartcampus.smart_campus.entity.ComputerEntity;
import com.smartcampus.smart_campus.entity.ComputerRepository;
import com.smartcampus.smart_campus.entity.EquipmentAllocationEntity;
import com.smartcampus.smart_campus.entity.EquipmentAllocationRepository;
import com.smartcampus.smart_campus.entity.EquipmentAllocationStatus;
import com.smartcampus.smart_campus.entity.EquipmentCategory;
import com.smartcampus.smart_campus.entity.EquipmentEntity;
import com.smartcampus.smart_campus.entity.EquipmentRepository;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ComputerAllocationBackfillService {

    static final String MIGRATION_KEY = "stage-3.2-computer-allocation-backfill";

    private final ComputerRepository computerRepository;
    private final EquipmentRepository equipmentRepository;
    private final EquipmentAllocationRepository allocationRepository;
    private final ApplicationMigrationMarkerRepository markerRepository;

    public ComputerAllocationBackfillService(
            ComputerRepository computerRepository,
            EquipmentRepository equipmentRepository,
            EquipmentAllocationRepository allocationRepository,
            ApplicationMigrationMarkerRepository markerRepository) {
        this.computerRepository = computerRepository;
        this.equipmentRepository = equipmentRepository;
        this.allocationRepository = allocationRepository;
        this.markerRepository = markerRepository;
    }

    @Transactional
    public MigrationResult backfill() {
        if (markerRepository.existsById(MIGRATION_KEY)) {
            return MigrationResult.skippedResult();
        }

        List<ComputerEntity> computers = computerRepository.findAllForEquipmentMigration();
        if (computers.isEmpty()) {
            throw new IllegalStateException(
                    "Cannot backfill equipment allocations because no computers were found.");
        }
        if (markerRepository.findByMigrationKeyForUpdate(MIGRATION_KEY).isPresent()) {
            return MigrationResult.skippedResult();
        }

        validateComputerAllocations(computers);
        Instant migrationTime = Instant.now();
        markerRepository.saveAndFlush(
                new ApplicationMigrationMarkerEntity(MIGRATION_KEY, migrationTime));
        return new MigrationResult(
                computers.size(),
                0,
                computers.size(),
                false);
    }

    private void validateComputerAllocations(List<ComputerEntity> computers) {
        Set<Long> equipmentIds = new HashSet<>();

        for (ComputerEntity computer : computers) {
            if (computer.getEquipment() == null) {
                throw new IllegalStateException(
                        "Computer " + computer.getId() + " has no equipment association.");
            }

            Long equipmentId = computer.getEquipment().getId();
            if (equipmentId == null) {
                throw new IllegalStateException(
                        "Computer " + computer.getId()
                                + " has an unsaved equipment association.");
            }
            EquipmentEntity equipment = equipmentRepository.findById(equipmentId)
                    .orElseThrow(() -> new IllegalStateException(
                            "Equipment " + equipmentId + " for computer "
                                    + computer.getId() + " was not found."));
            if (equipment.getCategory() != EquipmentCategory.COMPUTER) {
                throw new IllegalStateException(
                        "Equipment " + equipmentId + " associated with computer "
                                + computer.getId() + " is not category COMPUTER.");
            }
            if (!equipmentIds.add(equipmentId)) {
                throw new IllegalStateException(
                        "Equipment " + equipmentId
                                + " is associated with more than one computer.");
            }
            List<EquipmentAllocationEntity> history =
                    allocationRepository.findAllByEquipment_IdOrderByAllocatedAtDescIdDesc(
                            equipmentId);
            if (history.isEmpty()) {
                throw new IllegalStateException(
                        "Computer " + computer.getId()
                                + " has no allocation history. Complete the original Stage 3.2 "
                                + "backfill before deploying this allocation-authority change.");
            }
            long activeAllocations = history.stream()
                    .filter(allocation -> allocation.getStatus() == EquipmentAllocationStatus.ACTIVE)
                    .count();
            if (activeAllocations > 1) {
                throw new IllegalStateException(
                        "Equipment " + equipmentId + " has multiple active allocations.");
            }
        }
    }

    public record MigrationResult(
            int computersScanned,
            int allocationsCreated,
            int existingAllocationsMatched,
            boolean alreadyApplied) {

        private static MigrationResult skippedResult() {
            return new MigrationResult(0, 0, 0, true);
        }
    }

}
