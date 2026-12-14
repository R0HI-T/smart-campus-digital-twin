package com.smartcampus.smart_campus.migration;

import com.smartcampus.smart_campus.entity.ComputerEntity;
import com.smartcampus.smart_campus.entity.ComputerRepository;
import com.smartcampus.smart_campus.entity.DataSizeUnit;
import com.smartcampus.smart_campus.entity.EquipmentAllocationEntity;
import com.smartcampus.smart_campus.entity.EquipmentAllocationRepository;
import com.smartcampus.smart_campus.entity.EquipmentAllocationSource;
import com.smartcampus.smart_campus.entity.EquipmentCategory;
import com.smartcampus.smart_campus.entity.EquipmentEntity;
import com.smartcampus.smart_campus.entity.EquipmentRepository;
import com.smartcampus.smart_campus.entity.EquipmentStatus;
import com.smartcampus.smart_campus.entity.LabEntity;
import com.smartcampus.smart_campus.entity.RoomEntity;
import com.smartcampus.smart_campus.entity.RoomRepository;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ComputerEquipmentMigrationService {

    private static final int SEEDED_LAB_ROOM_NUMBER = 106;
    private static final String SEEDED_LAB_NAME = "DSA";
    private static final int SEEDED_CAMPUS_CODE = 3;
    private static final Set<Integer> SEEDED_COMPUTER_NUMBERS = Set.of(1, 2, 3, 4);

    private final ComputerRepository computerRepository;
    private final EquipmentRepository equipmentRepository;
    private final EquipmentAllocationRepository allocationRepository;
    private final RoomRepository roomRepository;

    public ComputerEquipmentMigrationService(
            ComputerRepository computerRepository,
            EquipmentRepository equipmentRepository,
            EquipmentAllocationRepository allocationRepository,
            RoomRepository roomRepository) {
        this.computerRepository = computerRepository;
        this.equipmentRepository = equipmentRepository;
        this.allocationRepository = allocationRepository;
        this.roomRepository = roomRepository;
    }

    @Transactional
    public MigrationResult migrate() {
        List<ComputerEntity> computers = computerRepository.findAllForEquipmentMigration();
        LabEntity seededLab = findSeededLab();
        List<ComputerEntity> seededComputers = validateSeededComputers(computers, seededLab);
        Map<Long, Long> equipmentOwners = validateExistingAssociations(computers);

        int unitsSet = setSeededUnits(seededComputers);
        int equipmentCreated = 0;
        int associationsCreated = 0;

        for (ComputerEntity computer : computers) {
            if (computer.getEquipment() != null) {
                continue;
            }

            String assetTag = assetTagFor(computer);
            Optional<EquipmentEntity> existingEquipment =
                    equipmentRepository.findByAssetTag(assetTag);
            EquipmentEntity equipment;
            if (existingEquipment.isPresent()) {
                equipment = existingEquipment.get();
                if (equipment.getCategory() != EquipmentCategory.COMPUTER) {
                    throw new IllegalStateException(
                            "Asset tag " + assetTag
                                    + " is already assigned to non-computer equipment.");
                }
                if (equipmentOwners.containsKey(equipment.getId())) {
                    throw new IllegalStateException(
                            "Asset tag " + assetTag
                                    + " is already associated with computer "
                                    + equipmentOwners.get(equipment.getId()) + ".");
                }
            } else {
                equipment = createEquipment(computer, assetTag);
                equipmentRepository.saveAndFlush(equipment);
                equipmentCreated++;
            }

            computer.setEquipment(equipment);
            computerRepository.saveAndFlush(computer);
            equipmentOwners.put(equipment.getId(), computer.getId());
            associationsCreated++;
        }

        return new MigrationResult(
                computers.size(),
                equipmentCreated,
                associationsCreated,
                unitsSet);
    }

    private LabEntity findSeededLab() {
        RoomEntity room = roomRepository.findByRoomNo(SEEDED_LAB_ROOM_NUMBER)
                .orElseThrow(() -> new IllegalStateException(
                        "Expected seeded lab room " + SEEDED_LAB_ROOM_NUMBER + " was not found."));
        if (!(room instanceof LabEntity lab)) {
            throw new IllegalStateException(
                    "Room " + SEEDED_LAB_ROOM_NUMBER + " is not a lab.");
        }
        if (!SEEDED_LAB_NAME.equals(lab.getLabName())) {
            throw new IllegalStateException(
                    "Room " + SEEDED_LAB_ROOM_NUMBER + " is not the expected DSA lab.");
        }
        if (lab.getFloor() == null
                || lab.getFloor().getBuilding() == null
                || lab.getFloor().getBuilding().getCampus() == null
                || lab.getFloor().getBuilding().getCampus().getCollegeCode()
                        != SEEDED_CAMPUS_CODE) {
            throw new IllegalStateException(
                    "The DSA lab is not connected to the expected seeded campus.");
        }
        return lab;
    }

    private List<ComputerEntity> validateSeededComputers(
            List<ComputerEntity> computers,
            LabEntity seededLab) {
        Set<Long> seededEquipmentIds = allocationRepository.findAllByLab_IdAndSource(
                        seededLab.getId(), EquipmentAllocationSource.LEGACY_BACKFILL)
                .stream()
                .map(EquipmentAllocationEntity::getEquipment)
                .map(EquipmentEntity::getId)
                .collect(java.util.stream.Collectors.toSet());
        List<ComputerEntity> seededComputers = computers.stream()
                .filter(computer -> computer.getEquipment() != null
                        && seededEquipmentIds.contains(computer.getEquipment().getId())
                        && SEEDED_COMPUTER_NUMBERS.contains(computer.getComputerNO()))
                .toList();

        Set<Integer> foundNumbers = new HashSet<>();
        for (ComputerEntity computer : seededComputers) {
            if (!foundNumbers.add(computer.getComputerNO())) {
                throw new IllegalStateException(
                        "The seeded DSA lab has duplicate computer number "
                                + computer.getComputerNO() + ".");
            }
            if (computer.getRam() != 16
                    || computer.getStorage() != 512
                    || !"i5 intel".equals(computer.getProcessor())) {
                throw new IllegalStateException(
                        "Seeded computer " + computer.getId()
                                + " has unexpected specifications.");
            }
        }

        if (!foundNumbers.equals(SEEDED_COMPUTER_NUMBERS)) {
            throw new IllegalStateException(
                    "Expected seeded DSA computer allocation history for computers 1 through 4; found "
                            + foundNumbers + ".");
        }
        return seededComputers;
    }

    private Map<Long, Long> validateExistingAssociations(List<ComputerEntity> computers) {
        Map<Long, Long> equipmentOwners = new HashMap<>();
        for (ComputerEntity computer : computers) {
            EquipmentEntity equipment = computer.getEquipment();
            if (equipment == null) {
                continue;
            }
            if (equipment.getCategory() != EquipmentCategory.COMPUTER) {
                throw new IllegalStateException(
                        "Computer " + computer.getId()
                                + " is associated with equipment that is not category COMPUTER.");
            }
            Long previousOwner = equipmentOwners.putIfAbsent(
                    equipment.getId(), computer.getId());
            if (previousOwner != null) {
                throw new IllegalStateException(
                        "Equipment " + equipment.getId()
                                + " is associated with multiple computers.");
            }
        }
        return equipmentOwners;
    }

    private int setSeededUnits(List<ComputerEntity> seededComputers) {
        int updated = 0;
        for (ComputerEntity computer : seededComputers) {
            if (computer.getRamUnit() != null && computer.getRamUnit() != DataSizeUnit.GB) {
                throw new IllegalStateException(
                        "Seeded computer " + computer.getId()
                                + " already has a conflicting RAM unit.");
            }
            if (computer.getStorageUnit() != null
                    && computer.getStorageUnit() != DataSizeUnit.GB) {
                throw new IllegalStateException(
                        "Seeded computer " + computer.getId()
                                + " already has a conflicting storage unit.");
            }
            if (computer.getRamUnit() == null) {
                computer.setRamUnit(DataSizeUnit.GB);
                updated++;
            }
            if (computer.getStorageUnit() == null) {
                computer.setStorageUnit(DataSizeUnit.GB);
                updated++;
            }
        }
        return updated;
    }

    private EquipmentEntity createEquipment(ComputerEntity computer, String assetTag) {
        EquipmentEntity equipment = new EquipmentEntity();
        equipment.setAssetTag(assetTag);
        equipment.setCategory(EquipmentCategory.COMPUTER);
        equipment.setEquipmentName(
                "Computer " + computer.getComputerNO() + " (ID " + computer.getId() + ")");
        equipment.setStatus(EquipmentStatus.UNKNOWN);
        return equipment;
    }

    private String assetTagFor(ComputerEntity computer) {
        return "CMP-" + computer.getId();
    }

    public record MigrationResult(
            int computersScanned,
            int equipmentCreated,
            int associationsCreated,
            int seededUnitFieldsSet) {
    }
}
